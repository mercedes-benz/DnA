package com.daimler.data.application.interceptor;

import java.io.IOException;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

import com.daimler.data.application.annotation.RequiresPatAuthorization;
import com.daimler.data.application.auth.UserStore;
import com.daimler.data.application.auth.UserStore.UserInfo;
import com.daimler.data.service.pat.cache.PatSecretValidator;
import com.daimler.data.service.pat.ratelimit.RateLimiter;
import com.daimler.data.service.pat.ratelimit.RateLimitDecision;
import com.daimler.data.controller.exceptions.GenericMessage;
import com.daimler.data.controller.exceptions.MessageDescription;
import com.daimler.data.dto.pat.PatPayload;
import com.daimler.data.dto.workspace.CodeServerWorkspaceVO;
import com.daimler.data.service.pat.PatCryptoService;
import com.daimler.data.service.workspace.WorkspaceService;
import com.fasterxml.jackson.databind.ObjectMapper;

@Component
@Lazy
@Slf4j
public class PatAuthorizationInterceptor implements HandlerInterceptor {
	private static final String AUTHORIZATION_HEADER = "Authorization";
	private static final String BEARER_PREFIX = "Bearer ";
	public static final String PAT_CONTEXT = "PAT_CONTEXT";

	private final PatCryptoService patCryptoService;
	private final PatSecretValidator secretValidator;
	private final RateLimiter rateLimiter;
	private final WorkspaceService workspaceService;
	private final UserStore userStore;
	private final ObjectMapper objectMapper;

	public PatAuthorizationInterceptor(PatCryptoService patCryptoService, PatSecretValidator secretValidator,
			WorkspaceService workspaceService, UserStore userStore, ObjectMapper objectMapper,
			RateLimiter rateLimiter) {
		this.patCryptoService = patCryptoService;
		this.secretValidator = secretValidator;
		this.rateLimiter = rateLimiter;
		this.workspaceService = workspaceService;
		this.userStore = userStore;
		this.objectMapper = objectMapper;
	}

	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
			throws Exception {
		userStore.clear();
		String userId = null;
		int tokenVersion = 0;
		boolean authorized = false;
		try {
			if (!(handler instanceof HandlerMethod)) {
				return deny(request, response, userId, tokenVersion, "404_HANDLER_NOT_FOUND",
						HttpServletResponse.SC_NOT_FOUND, "Not found");
			}

			Method method = ((HandlerMethod) handler).getMethod();
			RequiresPatAuthorization authorization = method.getAnnotation(RequiresPatAuthorization.class);
			if (authorization == null) {
				return deny(request, response, userId, tokenVersion, "403_HANDLER_NOT_ALLOWED",
						HttpServletResponse.SC_FORBIDDEN, "Forbidden");
			}

			String authorizationHeader = request.getHeader(AUTHORIZATION_HEADER);
			if (authorizationHeader == null || !authorizationHeader.startsWith(BEARER_PREFIX)
					|| authorizationHeader.substring(BEARER_PREFIX.length()).isBlank()) {
				return deny(request, response, userId, tokenVersion, "401_INVALID_AUTHORIZATION",
						HttpServletResponse.SC_UNAUTHORIZED,
						"Unauthorized: a valid personal access token must be supplied in the Authorization header as 'Bearer <token>'");
			}

			Optional<PatPayload> decrypted = patCryptoService
					.decrypt(authorizationHeader.substring(BEARER_PREFIX.length()).trim());
			if (decrypted.isEmpty()) {
				return deny(request, response, userId, tokenVersion, "401_INVALID_TOKEN",
						HttpServletResponse.SC_UNAUTHORIZED,
						"Unauthorized: the personal access token is malformed or could not be verified");
			}
			PatPayload payload = decrypted.get();
			userId = payload.getUserId();
			tokenVersion = payload.getTokenVersion();
			RateLimitDecision decision = rateLimiter.tryAcquire(
					userId + ":v" + tokenVersion);
			response.setHeader("X-RateLimit-Limit", String.valueOf(decision.getLimit()));
			response.setHeader("X-RateLimit-Remaining", String.valueOf(decision.getRemaining()));
			if (!decision.isAllowed()) {
				response.setHeader("Retry-After", String.valueOf(decision.getRetryAfterSeconds()));
				log.warn("PAT rate limit exceeded, userId={} tokenVersion={} method={} uri={} retryAfter={}",
						userId, tokenVersion, request.getMethod(), request.getRequestURI(),
						decision.getRetryAfterSeconds());
				return deny(request, response, userId, tokenVersion, "429_RATE_LIMITED",
						429, "Too many requests: rate limit exceeded for this token, please retry after "
								+ decision.getRetryAfterSeconds() + " seconds");
			}
			if (!secretValidator.validate(userId, tokenVersion, payload.getSecret())) {
				return deny(request, response, userId, tokenVersion, "401_REVOKED_OR_INVALID_TOKEN",
						HttpServletResponse.SC_UNAUTHORIZED,
						"Unauthorized: the personal access token has been revoked or is no longer valid");
			}

			List<String> permissions = payload.getPermissions() == null
					? Collections.emptyList() : payload.getPermissions();
			boolean hasRequiredPermission = false;
			for (String requiredPermission : authorization.anyOf()) {
				if (permissions.contains(requiredPermission)) {
					hasRequiredPermission = true;
					break;
				}
			}
			if (!hasRequiredPermission) {
				return deny(request, response, userId, tokenVersion, "403_INSUFFICIENT_PERMISSION",
						HttpServletResponse.SC_FORBIDDEN,
						"Forbidden: this token does not have the required authority ("
								+ String.join(", ", authorization.anyOf()) + ") to perform this action");
			}

			if (!hasWorkspaceAccess(request, payload)) {
				return deny(request, response, userId, tokenVersion, "403_WORKSPACE_ACCESS_DENIED",
						HttpServletResponse.SC_FORBIDDEN,
						"Forbidden: this token is not authorized to access the requested codespace/workspace");
			}

			UserInfo userInfo = UserInfo.builder().id(userId).userRole(Collections.emptyList()).build();
			userStore.setUserInfo(userInfo);
			userStore.setAuthType("PAT");
			userStore.setPatTokenVersion(tokenVersion);
			userStore.setPatPermissions(permissions);
			userStore.setPatCodeSpaceProjectNames(payload.getCodeSpaceProjectNames() == null
					? Collections.emptyList() : payload.getCodeSpaceProjectNames());
			request.setAttribute(PAT_CONTEXT, payload);
			logOutcome(request, userId, tokenVersion, "ALLOWED");
			authorized = true;
			return true;
		} catch (Exception e) {
			log.error("Unexpected error during PAT authorization, userId={} tokenVersion={} method={} uri={}",
					userId, tokenVersion, request.getMethod(), request.getRequestURI(), e);
			return deny(request, response, userId, tokenVersion, "403_AUTHORIZATION_ERROR",
					HttpServletResponse.SC_FORBIDDEN, "Forbidden");
		} finally {
			if (!authorized) {
				userStore.clear();
			}
		}
	}

	@Override
	public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler,
			Exception exception) {
		userStore.clear();
	}

	private boolean hasWorkspaceAccess(HttpServletRequest request, PatPayload payload) {
		Object pathVariables = request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
		if (!(pathVariables instanceof Map<?, ?>)) {
			log.info("PAT hasWorkspaceAccess - ENTRY: userId={} - no path variables present, skipping workspace check",
					payload.getUserId());
			return true;
		}
		Object workspaceId = ((Map<?, ?>) pathVariables).get("id");
		if (workspaceId == null) {
			log.info("PAT hasWorkspaceAccess - ENTRY: userId={} - no 'id' path variable present, skipping workspace check",
					payload.getUserId());
			return true;
		}
		log.info("PAT hasWorkspaceAccess - ENTRY: userId={} workspaceId={} tokenScopedProjects={}", payload.getUserId(),
				workspaceId, payload.getCodeSpaceProjectNames());
		try {
			CodeServerWorkspaceVO workspace = workspaceService.findByWorkspaceId(String.valueOf(workspaceId));
			if (workspace == null || workspace.getWorkspaceId() == null || workspace.getProjectDetails() == null) {
				log.warn("PAT workspace access denied, userId={} workspaceId={} reason=workspace_not_found_or_no_project_details workspaceNull={} projectDetailsNull={}",
						payload.getUserId(), workspaceId, workspace == null,
						workspace != null && workspace.getProjectDetails() == null);
				return false;
			}
			String projectName = workspace.getProjectDetails().getProjectName();
			log.info("PAT hasWorkspaceAccess - resolved workspace, userId={} workspaceId={} projectName={}",
					payload.getUserId(), workspace.getWorkspaceId(), projectName);
			if (projectName == null || payload.getCodeSpaceProjectNames() == null
					|| !payload.getCodeSpaceProjectNames().contains(projectName)) {
				log.warn("PAT workspace access denied, userId={} workspaceId={} projectName={} tokenScopedProjects={} reason=project_not_in_scope",
						payload.getUserId(), workspace.getWorkspaceId(), projectName, payload.getCodeSpaceProjectNames());
				return false;
			}
			String creator = payload.getUserId();
			String ownerId = workspace.getProjectDetails().getProjectOwner() != null
					? workspace.getProjectDetails().getProjectOwner().getId() : null;
			boolean owner = ownerId != null && Objects.equals(creator, ownerId);
			List<String> collaboratorIds = workspace.getProjectDetails().getProjectCollaborators() == null
					? Collections.emptyList()
					: workspace.getProjectDetails().getProjectCollaborators().stream()
							.map(user -> user == null ? null : user.getId()).collect(Collectors.toList());
			boolean collaborator = collaboratorIds.stream().anyMatch(id -> Objects.equals(creator, id));
			log.info("PAT hasWorkspaceAccess - ownership check, userId={} workspaceId={} ownerId={} owner={} collaboratorIds={} collaborator={}",
					creator, workspace.getWorkspaceId(), ownerId, owner, collaboratorIds, collaborator);
			if (!(owner || collaborator)) {
				log.warn("PAT workspace access denied, userId={} workspaceId={} reason=not_owner_or_collaborator",
						payload.getUserId(), workspace.getWorkspaceId());
			}
			return owner || collaborator;
		} catch (Exception e) {
			log.warn("Error evaluating PAT workspace access for userId={} workspaceId={}", payload.getUserId(),
					workspaceId, e);
			return false;
		}
	}

	private void writeError(HttpServletResponse response, int status, String message) throws IOException {
		response.setStatus(status);
		response.setContentType("application/json");
		response.setCharacterEncoding("UTF-8");
		GenericMessage errorMessage = new GenericMessage();
		errorMessage.addErrors(new MessageDescription(message));
		objectMapper.writeValue(response.getWriter(), errorMessage);
	}

	private boolean deny(HttpServletRequest request, HttpServletResponse response, String userId, int tokenVersion,
			String outcome, int status, String message) throws IOException {
		logOutcome(request, userId, tokenVersion, outcome);
		writeError(response, status, message);
		return false;
	}

	private void logOutcome(HttpServletRequest request, String userId, int tokenVersion, String outcome) {
		log.info("PAT request userId={} tokenVersion={} method={} uri={} outcome={}", userId, tokenVersion,
				request.getMethod(), request.getRequestURI(), outcome);
	}
}

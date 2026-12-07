package com.daimler.data.service.pat;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import com.daimler.data.application.auth.PatPermissions;
import com.daimler.data.controller.BuildDeployController;
import com.daimler.data.controller.DeploymentStatusSseController;
import com.daimler.data.controller.WorkspaceController;
import com.daimler.data.controller.exceptions.GenericMessage;
import com.daimler.data.controller.exceptions.MessageDescription;
import com.daimler.data.dto.pat.ExternalCodespaceInfoVO;
import com.daimler.data.dto.pat.ExternalDeploymentInfo;
import com.daimler.data.dto.workspace.CodeServerDeploymentDetailsVO;
import com.daimler.data.dto.workspace.CodeServerWorkspaceVO;
import com.daimler.data.dto.workspace.ManageDeployRequestDto;
import com.daimler.data.service.workspace.WorkspaceService;

import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class ExternalCodespaceServiceImpl implements ExternalCodespaceService {

	private final WorkspaceService workspaceService;
	private final WorkspaceController workspaceController;
	private final BuildDeployController buildDeployController;
	private final DeploymentStatusSseController deploymentStatusSseController;

	public ExternalCodespaceServiceImpl(WorkspaceService workspaceService, WorkspaceController workspaceController,
			BuildDeployController buildDeployController,
			DeploymentStatusSseController deploymentStatusSseController) {
		this.workspaceService = workspaceService;
		this.workspaceController = workspaceController;
		this.buildDeployController = buildDeployController;
		this.deploymentStatusSseController = deploymentStatusSseController;
	}

	@Override
	public ExternalCodespaceResult getCodespace(String userId, List<String> patCodeSpaceProjectNames,
			String workspaceId) {
		CodeServerWorkspaceVO existing = workspaceService.findByWorkspaceId(workspaceId);
		if (existing == null) {
			log.warn("External PAT getCodespace rejected, userId={} workspaceId={} reason=not_found", userId,
					workspaceId);
			return ExternalCodespaceResult.notFound();
		}
		CodeServerWorkspaceVO workspace = workspaceService.getById(userId, workspaceId);
		if (workspace == null || workspace.getProjectDetails() == null) {
			log.warn("External PAT getCodespace denied, userId={} workspaceId={} reason=pat_not_authorized_for_codespace",
					userId, workspaceId);
			return ExternalCodespaceResult.forbidden();
		}
		if (!isInPatScope(workspace, patCodeSpaceProjectNames)) {
			log.warn("External PAT getCodespace denied, userId={} workspaceId={} reason=project_not_in_pat_scope",
					userId, workspaceId);
			return ExternalCodespaceResult.forbidden();
		}
		return ExternalCodespaceResult.found(toInfo(workspace));
	}

	@Override
	public List<ExternalCodespaceInfoVO> getAllCodespaces(String userId, List<String> patCodeSpaceProjectNames) {
		List<CodeServerWorkspaceVO> workspaces = workspaceService.getAll(userId, 0, Integer.MAX_VALUE);
		return workspaces.stream()
				.filter(workspace -> workspace.getProjectDetails() != null)
				.filter(workspace -> isInPatScope(workspace, patCodeSpaceProjectNames))
				.map(this::toInfo)
				.collect(Collectors.toList());
	}

	private boolean isInPatScope(CodeServerWorkspaceVO workspace, List<String> patCodeSpaceProjectNames) {
		String projectName = workspace.getProjectDetails().getProjectName();
		return projectName != null && patCodeSpaceProjectNames != null
				&& patCodeSpaceProjectNames.contains(projectName);
	}

	@Override
	public ResponseEntity<?> deployCodespace(String userId, List<String> patPermissions,
			List<String> patCodeSpaceProjectNames, String workspaceId, ManageDeployRequestDto deployRequestDto) {
		if (deployRequestDto == null || deployRequestDto.getTargetEnvironment() == null) {
			log.warn("External PAT deployCodespace rejected, userId={} workspaceId={} reason=invalid_request",
					userId, workspaceId);
			return forbidden("Bad request: a valid targetEnvironment must be provided to deploy this codespace");
		}
		String targetEnvironment = deployRequestDto.getTargetEnvironment().name();
		String requiredPermission;
		if ("int".equalsIgnoreCase(targetEnvironment)) {
			requiredPermission = PatPermissions.DEPLOY_STAGING;
		} else if ("prod".equalsIgnoreCase(targetEnvironment)) {
			requiredPermission = PatPermissions.DEPLOY_PRODUCTION;
		} else {
			log.warn(
					"External PAT deployCodespace rejected, userId={} workspaceId={} reason=unknown_target_environment",
					userId, workspaceId);
			return forbidden("Bad request: unknown target environment '" + targetEnvironment + "'");
		}
		if (patPermissions == null || !patPermissions.contains(requiredPermission)) {
			log.warn(
					"External PAT deployCodespace denied, userId={} workspaceId={} targetEnvironment={} reason=insufficient_permission",
					userId, workspaceId, targetEnvironment);
			return forbidden("Forbidden: this token does not have the '" + requiredPermission
					+ "' authority required to deploy to the '" + targetEnvironment + "' environment");
		}

		ExternalCodespaceResult accessResult = getCodespace(userId, patCodeSpaceProjectNames, workspaceId);
		if (accessResult.getStatus() == ExternalCodespaceResult.Status.NOT_FOUND) {
			return ResponseEntity.status(HttpStatus.NOT_FOUND)
					.body(errorMessage("Codespace not found: no codespace exists with id '" + workspaceId + "'"));
		}
		if (accessResult.getStatus() == ExternalCodespaceResult.Status.FORBIDDEN) {
			return ResponseEntity.status(HttpStatus.FORBIDDEN)
					.body(errorMessage("Forbidden: this token is not authorized to access codespace '" + workspaceId
							+ "'. The token is scoped to specific projects and does not cover this codespace"));
		}

		log.info("External PAT deployCodespace triggered, userId={} workspaceId={} targetEnvironment={}", userId,
				workspaceId, targetEnvironment);
		return workspaceController.deployWorkspaceProject(workspaceId, deployRequestDto);
	}

	@Override
	public ResponseEntity<?> getCodespaceLogs(String userId, List<String> patCodeSpaceProjectNames,
			String workspaceId) {
		ExternalCodespaceResult accessResult = getCodespace(userId, patCodeSpaceProjectNames, workspaceId);
		ResponseEntity<GenericMessage> accessError = toAccessError(accessResult, workspaceId);
		if (accessError != null) {
			return accessError;
		}
		String projectName = accessResult.getData().getProjectName();
		log.info("External PAT getCodespaceLogs, userId={} workspaceId={} projectName={}", userId, workspaceId,
				projectName);
		return buildDeployController.getBuildLogsByProjectName(projectName);
	}

	@Override
	public ResponseEntity<?> getDeploymentStatus(String userId, List<String> patCodeSpaceProjectNames,
			String workspaceId, String environment) {
		ExternalCodespaceResult accessResult = getCodespace(userId, patCodeSpaceProjectNames, workspaceId);
		ResponseEntity<GenericMessage> accessError = toAccessError(accessResult, workspaceId);
		if (accessError != null) {
			return accessError;
		}
		if (!"int".equalsIgnoreCase(environment) && !"prod".equalsIgnoreCase(environment)) {
			return badRequest("Bad request: unknown environment '" + environment + "'");
		}
		String projectName = accessResult.getData().getProjectName();
		log.info("External PAT getDeploymentStatus, userId={} workspaceId={} projectName={} environment={}", userId,
				workspaceId, projectName, environment);
		return ResponseEntity.ok(deploymentStatusSseController.getDeploymentStatusData(projectName, environment));
	}

	@Override
	public ResponseEntity<?> deleteCodespaceBuildVersion(String userId, List<String> patPermissions,
			List<String> patCodeSpaceProjectNames, String workspaceId, String version) {
		if (patPermissions == null || !patPermissions.contains(PatPermissions.MANAGE_BUILDS)) {
			log.warn(
					"External PAT deleteCodespaceBuildVersion denied, userId={} workspaceId={} reason=insufficient_permission",
					userId, workspaceId);
			return forbidden("Forbidden: this token does not have the '" + PatPermissions.MANAGE_BUILDS
					+ "' authority required to modify build versions");
		}
		ExternalCodespaceResult accessResult = getCodespace(userId, patCodeSpaceProjectNames, workspaceId);
		ResponseEntity<GenericMessage> accessError = toAccessError(accessResult, workspaceId);
		if (accessError != null) {
			return accessError;
		}
		String projectName = accessResult.getData().getProjectName();
		log.info("External PAT deleteCodespaceBuildVersion, userId={} workspaceId={} projectName={} version={}",
				userId, workspaceId, projectName, version);
		return buildDeployController.deleteBuild(projectName, version);
	}

	private ExternalCodespaceInfoVO toInfo(CodeServerWorkspaceVO workspace) {
		ExternalCodespaceInfoVO info = new ExternalCodespaceInfoVO();
		info.setWorkspaceId(workspace.getWorkspaceId());
		info.setProjectName(workspace.getProjectDetails().getProjectName());
		info.setServerStatus(workspace.getServerStatus());
		if (workspace.getProjectDetails().getRecipeDetails() != null) {
			if (workspace.getProjectDetails().getRecipeDetails().getRecipeId() != null) {
				info.setRecipeId(workspace.getProjectDetails().getRecipeDetails().getRecipeId().toString());
			}
			if (workspace.getProjectDetails().getRecipeDetails().getCloudServiceProvider() != null) {
				info.setCloudServiceProvider(
						workspace.getProjectDetails().getRecipeDetails().getCloudServiceProvider().toString());
			}
		}
		info.setIntDeployment(deploymentInfo(workspace.getProjectDetails().getIntDeploymentDetails()));
		info.setProdDeployment(deploymentInfo(workspace.getProjectDetails().getProdDeploymentDetails()));
		return info;
	}

	private ExternalDeploymentInfo deploymentInfo(CodeServerDeploymentDetailsVO deployment) {
		if (deployment == null) {
			return null;
		}
		ExternalDeploymentInfo info = new ExternalDeploymentInfo();
		info.setLastDeploymentStatus(deployment.getLastDeploymentStatus());
		info.setDeploymentUrl(deployment.getDeploymentUrl());
		info.setLastDeployedBranch(deployment.getLastDeployedBranch());
		return info;
	}

	private ResponseEntity<GenericMessage> forbidden(String message) {
		return ResponseEntity.status(HttpStatus.FORBIDDEN).body(errorMessage(message));
	}

	private ResponseEntity<GenericMessage> badRequest(String message) {
		return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(errorMessage(message));
	}

	private GenericMessage errorMessage(String message) {
		GenericMessage response = new GenericMessage();
		response.addErrors(new MessageDescription(message));
		return response;
	}

	private ResponseEntity<GenericMessage> toAccessError(ExternalCodespaceResult accessResult, String workspaceId) {
		if (accessResult.getStatus() == ExternalCodespaceResult.Status.NOT_FOUND) {
			return ResponseEntity.status(HttpStatus.NOT_FOUND)
					.body(errorMessage("Codespace not found: no codespace exists with id '" + workspaceId + "'"));
		}
		if (accessResult.getStatus() == ExternalCodespaceResult.Status.FORBIDDEN) {
			return ResponseEntity.status(HttpStatus.FORBIDDEN)
					.body(errorMessage("Forbidden: this token is not authorized to access codespace '" + workspaceId
							+ "'. The token is scoped to specific projects and does not cover this codespace"));
		}
		return null;
	}
}

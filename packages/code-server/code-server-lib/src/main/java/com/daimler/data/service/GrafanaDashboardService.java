package com.daimler.data.service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.daimler.data.db.entities.CodeServerWorkspaceNsql;
import com.daimler.data.db.json.CodeServerProjectDetails;
import com.daimler.data.db.json.UserInfo;
import com.daimler.data.db.repo.workspace.WorkspaceCustomRepository;
import com.daimler.data.db.repo.workspace.WorkspaceRepository;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import com.daimler.data.dto.GrafanaDashboardResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class GrafanaDashboardService {

    @Value("${grafana.dashboard.api.url}")
    private String apiUrl;

    @Value("${grafana.dashboard.api.key}")
    private String apiKey;

    @Autowired
    private RestTemplate restTemplate;

    @Autowired
    private WorkspaceCustomRepository workspaceCustomRepository;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    public GrafanaDashboardResponse fetchDashboardData(String projectName, List<String> userEmails, List<String> workspaceIds) {
        ProjectDashboardContext context = resolveProjectDashboardContext(projectName, userEmails, workspaceIds);
        userEmails = context.userEmails;
        workspaceIds = context.workspaceIds;

        if (projectName != null && !projectName.trim().isEmpty() && workspaceIds.isEmpty()) {
            return createDiagnosticResponse("MISSING_WORKSPACE_IDS",
                    "Could not find any active workspace IDs for project '" + projectName.trim() + "'.");
        }

        try {
            Map<String, Object> requestBody = new HashMap<>();
            if (projectName != null && !projectName.trim().isEmpty()) {
                requestBody.put("project_name", projectName);
            }
            if (userEmails != null && !userEmails.isEmpty()) {
                requestBody.put("user_emails", userEmails);
            }
            if (workspaceIds != null && !workspaceIds.isEmpty()) {
                requestBody.put("workspace_ids", workspaceIds);
            }

            HttpHeaders headers = new HttpHeaders();
            headers.set("Accept", "application/json");
            headers.set("Content-Type", "application/json");
            if (apiKey != null && !apiKey.trim().isEmpty()) {
                headers.set("api-key", apiKey);
            }

            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);

            log.info("Calling Grafana dashboard API for project={}; endpoint={}; userEmails={}; workspaceIds={}; requestPayload={}",
                    projectName,
                    apiUrl,
                    userEmails != null ? userEmails.size() : 0,
                    workspaceIds != null ? workspaceIds.size() : 0,
                    requestBody);
            ResponseEntity<String> response = restTemplate.exchange(
                    apiUrl,
                    HttpMethod.POST,
                    entity,
                    String.class
            );

            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                ObjectMapper objectMapper = new ObjectMapper();
                JsonNode root = objectMapper.readTree(response.getBody());

                JsonNode responseNode = root;
                if (root.has("data")) {
                    responseNode = root.get("data");
                } else if (root.has("result")) {
                    responseNode = root.get("result");
                }

                GrafanaDashboardResponse dashboardResponse =
                        objectMapper.treeToValue(responseNode, GrafanaDashboardResponse.class);

                if (dashboardResponse.getDashboardUid() == null || dashboardResponse.getDashboardUid().trim().isEmpty()) {
                    String dashboardUrlUid = extractDashboardUidFromUrl(dashboardResponse.getDashboardUrl());
                    if (dashboardUrlUid != null) {
                        dashboardResponse.setDashboardUid(dashboardUrlUid);
                        log.info("Extracted Grafana dashboard UID from dashboard URL: project={}; dashboardUid={}",
                                projectName, dashboardUrlUid);
                    }
                }

                if (dashboardResponse.getDashboardUid() == null || dashboardResponse.getDashboardUid().trim().isEmpty()) {
                    if (context.existingDashboardUid != null && !context.existingDashboardUid.trim().isEmpty()) {
                        dashboardResponse.setDashboardUid(context.existingDashboardUid.trim());
                        log.info("Preserving existing Grafana dashboard UID: project={}; dashboardUid={}",
                                projectName, context.existingDashboardUid);
                    }
                }

                if (dashboardResponse.getDashboardUid() != null && !dashboardResponse.getDashboardUid().trim().isEmpty()) {
                    String dashboardUid = dashboardResponse.getDashboardUid().trim();
                    dashboardResponse.setDashboardUid(dashboardUid);
                    syncDashboardUid(projectName, dashboardUid);
                }

                if (!isUsableDashboardResponse(dashboardResponse)) {
                    log.warn("Grafana dashboard API returned an unusable response: project={}; status={}; responseBody={}",
                            projectName, response.getStatusCodeValue(), response.getBody());
                    return createDiagnosticResponse("HTTP_200_UNUSABLE_RESPONSE",
                            "External API returned JSON, but no usable dashboard fields were found.");
                }

                dashboardResponse.setExternalCallStatus("HTTP_" + response.getStatusCodeValue() + "_SUCCESS");
                dashboardResponse.setExternalCallError(null);

                log.info("Grafana dashboard API response: project={}; status={}; dashboardId={}; dashboardUid={}; dashboardUrl={}; dashboardCreated={}; permissionsUpdatedFor={}; notOnboardedUsers={}",
                        projectName,
                        response.getStatusCodeValue(),
                        dashboardResponse.getDashboardId(),
                        dashboardResponse.getDashboardUid(),
                        dashboardResponse.getDashboardUrl(),
                        dashboardResponse.getDashboardCreated(),
                        dashboardResponse.getPermissionsUpdatedFor(),
                        dashboardResponse.getNotOnboardedUsers());
                return dashboardResponse;
            }

            log.warn("Grafana dashboard API call failed: project={}; status={}; responseBody={}",
                    projectName,
                    response.getStatusCodeValue(),
                    response.getBody());
            if (response.getBody() == null) {
                return createDiagnosticResponse("HTTP_" + response.getStatusCodeValue() + "_NO_BODY",
                        "External API responded successfully but returned an empty response body.");
            }
            return createDiagnosticResponse("HTTP_" + response.getStatusCodeValue() + "_FAILED",
                    "External API returned a non-success HTTP status.");

        } catch (HttpStatusCodeException e) {
            String responseBody = e.getResponseBodyAsString();
            log.error("Grafana dashboard API returned HTTP error: project={}; endpoint={}; status={}; statusText={}; responseBody={}; exception={}",
                    projectName,
                    apiUrl,
                    e.getStatusCode().value(),
                    e.getStatusText(),
                    responseBody,
                    e.getMessage(),
                    e);
            String externalError = "External API returned HTTP " + e.getStatusCode().value() + ": " + e.getStatusText();
            if (responseBody != null && !responseBody.trim().isEmpty()) {
                String detail = responseBody.trim();
                if (detail.length() > 1000) {
                    detail = detail.substring(0, 1000) + "...";
                }
                externalError += " - " + detail;
            }
            return createDiagnosticResponse("HTTP_" + e.getStatusCode().value() + "_ERROR",
                    externalError);
        } catch (ResourceAccessException e) {
            log.error("Grafana dashboard API could not be reached: project={}; endpoint={}; exceptionType={}; exception={}",
                    projectName,
                    apiUrl,
                    e.getClass().getSimpleName(),
                    e.getMessage(),
                    e);
            return createDiagnosticResponse("UNREACHABLE",
                    "External API could not be reached: " + e.getClass().getSimpleName());
        } catch (Exception e) {
            log.error("Exception while calling or parsing the Grafana dashboard API: project={}; endpoint={}; exceptionType={}; exception={}",
                    projectName,
                    apiUrl,
                    e.getClass().getSimpleName(),
                    e.getMessage(),
                    e);
            return createDiagnosticResponse("LOCAL_ERROR",
                    "The application failed while calling or parsing the external API: " + e.getClass().getSimpleName());
        }
    }

    private GrafanaDashboardResponse createDiagnosticResponse(String status, String error) {
        GrafanaDashboardResponse response = new GrafanaDashboardResponse();
        response.setExternalCallStatus(status);
        response.setExternalCallError(error);
        response.setDashboardCreated(false);
        return response;
    }

    private boolean isUsableDashboardResponse(GrafanaDashboardResponse response) {
        if (response == null) {
            return false;
        }
        return response.getDashboardId() != null
                || (response.getDashboardUid() != null && !response.getDashboardUid().trim().isEmpty())
                || Boolean.TRUE.equals(response.getDashboardCreated())
                || (response.getPermissionsUpdatedFor() != null && !response.getPermissionsUpdatedFor().isEmpty())
                || (response.getNotOnboardedUsers() != null && !response.getNotOnboardedUsers().isEmpty());
    }

    private ProjectDashboardContext resolveProjectDashboardContext(String projectName, List<String> userEmails,
                                                                     List<String> workspaceIds) {
        Set<String> resolvedEmails = new LinkedHashSet<>();
        Set<String> resolvedWorkspaceIds = new LinkedHashSet<>();
        String existingDashboardUid = null;

        addNormalizedValues(resolvedEmails, userEmails);
        addNormalizedValues(resolvedWorkspaceIds, workspaceIds);

        if (projectName == null || projectName.trim().isEmpty()) {
            return new ProjectDashboardContext(new ArrayList<>(resolvedEmails),
                    new ArrayList<>(resolvedWorkspaceIds), existingDashboardUid);
        }

        try {
            List<String> projectWorkspaceIds = workspaceCustomRepository.getWorkspaceIdsByProjectName(projectName.trim());
            addNormalizedValues(resolvedWorkspaceIds, projectWorkspaceIds);

            List<CodeServerWorkspaceNsql> projectEntities = workspaceCustomRepository.findAll();
            if (projectEntities != null) {
                for (CodeServerWorkspaceNsql entity : projectEntities) {
                    if (entity == null || entity.getData() == null || entity.getData().getProjectDetails() == null) {
                        continue;
                    }
                    CodeServerProjectDetails details = entity.getData().getProjectDetails();
                    if (details.getProjectName() == null
                            || !details.getProjectName().equalsIgnoreCase(projectName.trim())) {
                        continue;
                    }
                    if ("DELETED".equalsIgnoreCase(entity.getData().getStatus())) {
                        continue;
                    }

                    addNormalizedEmail(resolvedEmails,
                            entity.getData().getWorkspaceOwner() != null ? entity.getData().getWorkspaceOwner().getEmail() : null);
                    addNormalizedEmail(resolvedEmails,
                            details.getProjectOwner() != null ? details.getProjectOwner().getEmail() : null);
                    if (details.getProjectCollaborators() != null) {
                        for (UserInfo collaborator : details.getProjectCollaborators()) {
                            if (collaborator != null) {
                                addNormalizedEmail(resolvedEmails, collaborator.getEmail());
                            }
                        }
                    }
                    if (existingDashboardUid == null && details.getGrafanaDashboardUid() != null
                            && !details.getGrafanaDashboardUid().trim().isEmpty()) {
                        existingDashboardUid = details.getGrafanaDashboardUid().trim();
                    }
                }
            }

            // Direct project lookup fallback
            CodeServerWorkspaceNsql projectEntity = workspaceCustomRepository.findbyProjectName(projectName.trim());
            if (projectEntity != null && projectEntity.getData() != null) {
                if (projectEntity.getData().getWorkspaceId() != null) {
                    addNormalizedValues(resolvedWorkspaceIds,
                            java.util.Collections.singletonList(projectEntity.getData().getWorkspaceId()));
                }

                CodeServerProjectDetails projectDetails = projectEntity.getData().getProjectDetails();
                if (projectDetails != null) {
                    if (projectEntity.getData().getWorkspaceOwner() != null) {
                        addNormalizedEmail(resolvedEmails,
                                projectEntity.getData().getWorkspaceOwner().getEmail());
                    }
                    if (projectDetails.getProjectOwner() != null) {
                        addNormalizedEmail(resolvedEmails, projectDetails.getProjectOwner().getEmail());
                    }
                    if (projectDetails.getProjectCollaborators() != null) {
                        for (UserInfo collaborator : projectDetails.getProjectCollaborators()) {
                            if (collaborator != null) {
                                addNormalizedEmail(resolvedEmails, collaborator.getEmail());
                            }
                        }
                    }
                    if (projectDetails.getGrafanaDashboardUid() != null
                            && !projectDetails.getGrafanaDashboardUid().trim().isEmpty()) {
                        existingDashboardUid = projectDetails.getGrafanaDashboardUid().trim();
                    }
                }
            }
        } catch (Exception e) {
            log.warn("Could not resolve Grafana project context from the workspace repository: project={}; exception={}",
                    projectName, e.getMessage(), e);
        }

        return new ProjectDashboardContext(new ArrayList<>(resolvedEmails),
                new ArrayList<>(resolvedWorkspaceIds), existingDashboardUid);
    }

    private void syncDashboardUid(String projectName, String dashboardUid) {
        if (projectName == null || projectName.trim().isEmpty()
                || dashboardUid == null || dashboardUid.trim().isEmpty()) {
            return;
        }
        try {
            List<CodeServerWorkspaceNsql> entitiesToUpdate = new ArrayList<>();
            List<CodeServerWorkspaceNsql> projectEntities = workspaceCustomRepository.findAll();
            if (projectEntities != null) {
                for (CodeServerWorkspaceNsql entity : projectEntities) {
                    if (entity == null || entity.getData() == null || entity.getData().getProjectDetails() == null) {
                        continue;
                    }
                    if ("DELETED".equalsIgnoreCase(entity.getData().getStatus())) {
                        continue;
                    }
                    String entityProjectName = entity.getData().getProjectDetails().getProjectName();
                    if (entityProjectName != null && entityProjectName.equalsIgnoreCase(projectName.trim())) {
                        entity.getData().getProjectDetails().setGrafanaDashboardUid(dashboardUid);
                        entitiesToUpdate.add(entity);
                    }
                }
            }
            CodeServerWorkspaceNsql directProjectEntity = workspaceCustomRepository.findbyProjectName(projectName.trim());
            if (directProjectEntity != null && directProjectEntity.getData() != null
                    && directProjectEntity.getData().getProjectDetails() != null) {
                boolean alreadyIncluded = false;
                for (CodeServerWorkspaceNsql entityToUpdate : entitiesToUpdate) {
                    if (entityToUpdate == directProjectEntity
                            || (entityToUpdate.getId() != null
                                    && entityToUpdate.getId().equals(directProjectEntity.getId()))) {
                        alreadyIncluded = true;
                        break;
                    }
                }
                if (!alreadyIncluded) {
                    directProjectEntity.getData().getProjectDetails().setGrafanaDashboardUid(dashboardUid.trim());
                    entitiesToUpdate.add(directProjectEntity);
                }
            }
            if (!entitiesToUpdate.isEmpty()) {
                workspaceRepository.saveAllAndFlush(entitiesToUpdate);
                log.info("Grafana dashboard UID synchronized across project workspaces: project={}; dashboardUid={}; workspaceCount={}",
                        projectName, dashboardUid, entitiesToUpdate.size());
            }
        } catch (Exception e) {
            log.warn("Could not synchronize Grafana dashboard UID across project workspaces: project={}; dashboardUid={}; exception={}",
                    projectName, dashboardUid, e.getMessage(), e);
        }
    }

    private void addNormalizedValues(Set<String> target, List<String> values) {
        if (values == null) {
            return;
        }
        for (String value : values) {
            if (value != null && !value.trim().isEmpty()) {
                target.add(value.trim());
            }
        }
    }

    private void addNormalizedEmail(Set<String> target, String email) {
        if (email != null && !email.trim().isEmpty()) {
            target.add(email.trim());
        }
    }

    private String extractDashboardUidFromUrl(String dashboardUrl) {
        if (dashboardUrl == null || dashboardUrl.trim().isEmpty()) {
            return null;
        }
        String[] segments = dashboardUrl.split("[/?]");
        for (int i = 0; i < segments.length - 1; i++) {
            if (("d".equalsIgnoreCase(segments[i]) || "d-solo".equalsIgnoreCase(segments[i]))
                    && segments[i + 1] != null
                    && !segments[i + 1].trim().isEmpty()) {
                return segments[i + 1].trim();
            }
        }
        return null;
    }

    private static class ProjectDashboardContext {
        private final List<String> userEmails;
        private final List<String> workspaceIds;
        private final String existingDashboardUid;

        private ProjectDashboardContext(List<String> userEmails, List<String> workspaceIds, String existingDashboardUid) {
            this.userEmails = userEmails;
            this.workspaceIds = workspaceIds;
            this.existingDashboardUid = existingDashboardUid;
        }
    }
}
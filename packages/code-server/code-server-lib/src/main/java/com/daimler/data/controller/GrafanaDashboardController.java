package com.daimler.data.controller;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.daimler.data.dto.GrafanaDashboardResponse;
import com.daimler.data.service.GrafanaDashboardService;

/**
 * Controller is responsible to integrate Grafana Log Server Dashboard
 * Using the Onboarding rest api provided by Grafana Dashboard
 * 
 * GrafanaDashboardController
 */
@RestController
@RequestMapping("/api")
public class GrafanaDashboardController {

    @Autowired
    private GrafanaDashboardService grafanaDashboardService;

    @GetMapping("/grafana-dashboard")
    public ResponseEntity<Map<String, Object>> getGrafanaDashboardData(
            @RequestParam(required = false, name = "project_name") String projectName,
            @RequestParam(required = false, name = "user_emails[]") List<String> userEmailsBracketed,
            @RequestParam(required = false, name = "user_emails") List<String> userEmails,
            @RequestParam(required = false, name = "workspace_ids[]") List<String> workspaceIdsBracketed,
            @RequestParam(required = false, name = "workspace_ids") List<String> workspaceIdsPlain) {

        List<String> resolvedUserEmails = mergeParameterValues(userEmails, userEmailsBracketed);
        List<String> resolvedWorkspaceIds = mergeParameterValues(workspaceIdsPlain, workspaceIdsBracketed);

        GrafanaDashboardResponse responseBody = grafanaDashboardService.fetchDashboardData(
                projectName, resolvedUserEmails, resolvedWorkspaceIds);

        if (responseBody == null) {
            Map<String, Object> emptyResponse = new HashMap<>();
            emptyResponse.put("dashboard_id", null);
            emptyResponse.put("dashboard_uid", null);
            emptyResponse.put("dashboard_url", null);
            emptyResponse.put("dashboard_created", false);
            emptyResponse.put("permissions_updated_for", new ArrayList<>());
            emptyResponse.put("not_onboarded_users", new ArrayList<>());
            emptyResponse.put("external_call_status", "NO_RESPONSE_OBJECT");
            emptyResponse.put("external_call_error", "The application did not receive a Grafana dashboard response.");
            return ResponseEntity.ok(emptyResponse);
        }

        Map<String, Object> responseMap = new HashMap<>();
        responseMap.put("dashboard_id", responseBody.getDashboardId());
        responseMap.put("dashboard_uid", responseBody.getDashboardUid());
        responseMap.put("dashboard_url", responseBody.getDashboardUrl());
        responseMap.put("dashboard_created", responseBody.getDashboardCreated());
        responseMap.put("permissions_updated_for", responseBody.getPermissionsUpdatedFor());
        responseMap.put("not_onboarded_users", responseBody.getNotOnboardedUsers());
        responseMap.put("external_call_status", responseBody.getExternalCallStatus());
        responseMap.put("external_call_error", responseBody.getExternalCallError());
        return ResponseEntity.ok(responseMap);
    }

    private List<String> mergeParameterValues(List<String> plain, List<String> bracketed) {
        List<String> merged = new ArrayList<>();
        if (plain != null) {
            merged.addAll(plain);
        }
        if (bracketed != null) {
            merged.addAll(bracketed);
        }
        return merged;
    }
}
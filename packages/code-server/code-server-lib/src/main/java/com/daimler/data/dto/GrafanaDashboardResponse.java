package com.daimler.data.dto;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonIgnore;

import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class GrafanaDashboardResponse {

    @JsonProperty("dashboard_id")
    @JsonAlias({"dashboardId", "id"})
    private Integer dashboardId;

    @JsonProperty("dashboard_uid")
    @JsonAlias({"project_uid", "projectUid", "uid", "dashboardUid"})
    private String dashboardUid;

    @JsonProperty("dashboard_url")
    @JsonAlias({"dashboardUrl", "url"})
    private String dashboardUrl;

    @JsonProperty("dashboard_created")
    @JsonAlias({"dashboardCreated", "created"})
    private Boolean dashboardCreated;

    @JsonProperty("permissions_updated_for")
    @JsonAlias({"permissionsUpdatedFor"})
    private List<String> permissionsUpdatedFor;

    @JsonProperty("not_onboarded_users")
    @JsonAlias({"notOnboardedUsers"})
    private List<String> notOnboardedUsers;

    @JsonIgnore
    private String externalCallStatus;

    @JsonIgnore
    private String externalCallError;
}
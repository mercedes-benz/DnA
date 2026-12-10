package com.daimler.data.service.scheduler;

import java.util.Locale;
import java.net.InetSocketAddress;
import java.util.Arrays;
import java.util.List;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestTemplate;

import com.daimler.data.service.ArgoCdService;
import com.daimler.data.service.ServiceDowntimeService;

import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;

@Component
@Slf4j
public class ServiceDowntimeDetectorJob {

    private static final String ARGOCD_DOWN_MESSAGE =
            "ArgoCD is unavailable. Deployment operations may be affected.";

    private static final String HARBOR_DOWN_MESSAGE =
            "Harbor registry is unavailable. Pushing and pulling container images may fail.";
    private static final List<String> HARBOR_CRITICAL_COMPONENTS = Arrays.asList("core", "database", "redis", "registry");
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Autowired
    private ServiceDowntimeService serviceDowntimeService;

    @Autowired
    private ArgoCdService argoCdService;

    @Value("${alice.aliceBaseUrl:}")
    private String aliceBaseUrl;

    @Value("${vaultIntegration.service.baseUrl:}")
    private String vaultBaseUrl;

    @Value("${codeServer.git.enterprise.url:}")
    private String gheBaseUri;

    @Value("${downtime.check.artifactory.url:}")
    private String artifactoryUrl;

    @Value("${downtime.check.sso.url:}")
    private String ssoUrl;

    @Value("${downtime.check.harbor.url:}")
    private String harborUrl;

    // @Value("${downtime.check.argocd.repoServerUrl:}")
    // private String argocdRepoServerUrl;

    // @Value("${downtime.check.argocd.controllerUrl:}")
    // private String argocdControllerUrl;

    @Autowired
    @Qualifier("gitCollaboratorRestTemplate")
    private RestTemplate restTemplate;

    @Scheduled(fixedDelayString = "#{${downtime.check.intervalSeconds:60} * 1000}", initialDelay = 15000)
    @SchedulerLock(name = "serviceDowntimeDetectorJob", lockAtMostFor = "2m", lockAtLeastFor = "30s")
    public void checkServices() {
        runCheck("GitHub Runner", () -> checkHttpService("GitHub Runner", gheBaseUri, "",
                "GitHub Runner / GitHub API is unreachable. Build and deploy operations may be delayed."));
        runCheck("MB Artifactory", () -> checkHttpService("MB Artifactory", artifactoryUrl, "/api/v1/system/liveness",
                "MB Artifactory is unavailable. Dependency resolution and builds may fail."));
        runCheck("ALICE Auth", () -> checkHttpService("ALICE Auth", aliceBaseUrl, "/healthz",
                "ALICE Auth service is unavailable. User entitlement checks may fail."));
        runCheck("SSO", () -> checkHttpService("SSO", ssoUrl, "/.well-known/openid-configuration",
                "SSO service is unavailable. Login and authentication may be affected."));
        runCheck("Vault", () -> checkHttpService("Vault", vaultBaseUrl, "/healthz?checkVault=true",
                "Vault service is unavailable. Secret management operations may fail."));
        // runCheck("ArgoCD / Cluster", this::checkArgoCd);
         runCheck("ArgoCD / Cluster", () -> checkHttpService("ArgoCD / Cluster", argoCdService.getArgocdBaseUrl(),
                "/healthz", ARGOCD_DOWN_MESSAGE));
        runCheck("Harbor Registry", this::checkHarbor);
    }

    private void checkHttpService(String name, String baseUrl, String path, String downMessage) {
        if (isUnconfigured(baseUrl)) {
            log.debug("Skipping health check for {} because its base URL is not configured", name);
            return;
        }

        String url = baseUrl.replaceAll("/+$", "") + path;
        try {
            ResponseEntity<String> response = restTemplate.getForEntity(url, String.class);
            if (response.getStatusCodeValue() >= 500) {
                serviceDowntimeService.markDown(name,
                        downMessage + " (HTTP " + response.getStatusCodeValue() + ")");
                return;
            }
        } catch (HttpClientErrorException e) {
            serviceDowntimeService.markUp(name);
            return;
        } catch (HttpServerErrorException e) {
            serviceDowntimeService.markDown(name,
                    downMessage + " (HTTP " + e.getStatusCode().value() + ")");
            return;
        } catch (Exception e) {
            log.warn("Health check failed for {}: {}", name, e.getMessage());
            serviceDowntimeService.markDown(name, downMessage);
            return;
        }

        serviceDowntimeService.markUp(name);
    }

    private void checkArgoCd() {
        String name = "ArgoCD / Cluster";
                String[][] httpComponents = {
                {"argocd-server", argoCdService.getArgocdBaseUrl(), "/healthz"},
                // {"argocd-repo-server", argocdRepoServerUrl, "/healthz?full=true"},
                // {"argocd-application-controller", argocdControllerUrl, "/healthz"}
        };
        boolean anyConfigured = false;
        for (String[] component : httpComponents) {
            String componentName = component[0];
            if (isUnconfigured(component[1])) {
                continue;
            }
            anyConfigured = true;
            String url = component[1].replaceAll("/+$", "") + component[2];
            try {
                ResponseEntity<String> response = restTemplate.getForEntity(url, String.class);
                if (response.getStatusCodeValue() >= 500) {
                    serviceDowntimeService.markDown(name, ARGOCD_DOWN_MESSAGE
                            + " (" + componentName + " HTTP " + response.getStatusCodeValue() + ")");
                    return;
                }
            } catch (HttpClientErrorException e) {
                // 4xx means the component answered, so treat it as up
            } catch (HttpServerErrorException e) {
                serviceDowntimeService.markDown(name, ARGOCD_DOWN_MESSAGE
                        + " (" + componentName + " HTTP " + e.getStatusCode().value() + ")");
                return;
            } catch (Exception e) {
                log.warn("Health check failed for {} ({}): {}", name, componentName, e.getMessage());
                serviceDowntimeService.markDown(name, ARGOCD_DOWN_MESSAGE + " (" + componentName + " unreachable)");
                return;
            }
        }
        if (!anyConfigured) {
            log.debug("Skipping health check for {} because no ArgoCD URL is configured", name);
            return;
        }
        serviceDowntimeService.markUp(name);
    }

        private void checkHarbor() {
        String name = "Harbor Registry";
        if (isUnconfigured(harborUrl)) {
            log.debug("Skipping health check for {} because its base URL is not configured", name);
            return;
        }

        String url = harborUrl.replaceAll("/+$", "") + "/api/v2.0/health";
        try {
            ResponseEntity<String> response = restTemplate.getForEntity(url, String.class);
            JsonNode components = OBJECT_MAPPER.readTree(response.getBody()).path("components");
            for (JsonNode component : components) {
                String componentName = component.path("name").asText();
                if (HARBOR_CRITICAL_COMPONENTS.contains(componentName)
                        && !"healthy".equalsIgnoreCase(component.path("status").asText())) {
                    serviceDowntimeService.markDown(name, HARBOR_DOWN_MESSAGE + " (" + componentName + " unhealthy)");
                    return;
                }
            }
        } catch (HttpClientErrorException e) {
            serviceDowntimeService.markUp(name);
            return;
        } catch (HttpServerErrorException e) {
            serviceDowntimeService.markDown(name, HARBOR_DOWN_MESSAGE + " (HTTP " + e.getStatusCode().value() + ")");
            return;
        } catch (Exception e) {
            log.warn("Health check failed for {}: {}", name, e.getMessage());
            serviceDowntimeService.markDown(name, HARBOR_DOWN_MESSAGE);
            return;
        }

        serviceDowntimeService.markUp(name);
    }

    private void runCheck(String name, Runnable check) {
        try {
            check.run();
        } catch (Exception e) {
            log.warn("Service check failed for {}: {}", name, e.getMessage());
        }
    }

    private boolean isUnconfigured(String baseUrl) {
        return baseUrl == null || baseUrl.trim().isEmpty()
                || baseUrl.trim().toUpperCase(Locale.ROOT).startsWith("XXXX");
    }
}

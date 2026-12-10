package com.daimler.data.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import com.daimler.data.application.auth.PatPermissions;
import com.daimler.data.application.auth.UserStore;
import com.daimler.data.controller.exceptions.GenericMessage;
import com.daimler.data.dto.workspace.CodeServerWorkspaceVO;
import com.daimler.data.dto.workspace.CodeServerProjectDetailsVO;
import com.daimler.data.dto.workspace.ManageDeployRequestDto;
import com.daimler.data.dto.workspace.buildDeploy.LogsListResponseVO;
import com.daimler.data.service.pat.ExternalCodespaceService;
import com.daimler.data.service.pat.ExternalCodespaceServiceImpl;
import com.daimler.data.service.workspace.WorkspaceService;

class ExternalCodespaceControllerTest {
	private UserStore userStore;
	private WorkspaceController workspaceController;
	private BuildDeployController buildDeployController;
	private DeploymentStatusSseController deploymentStatusSseController;
	private WorkspaceService workspaceService;
	private ExternalCodespaceController controller;

	@BeforeEach
	void setUp() {
		userStore = new UserStore();
		userStore.setUserInfo(UserStore.UserInfo.builder().id("creator").build());
		workspaceController = mock(WorkspaceController.class);
		buildDeployController = mock(BuildDeployController.class);
		deploymentStatusSseController = mock(DeploymentStatusSseController.class);
		workspaceService = mock(WorkspaceService.class);

		CodeServerWorkspaceVO workspace = new CodeServerWorkspaceVO();
		workspace.setId("workspace-1");
		workspace.setWorkspaceId("workspace-1");
		CodeServerProjectDetailsVO projectDetails = new CodeServerProjectDetailsVO();
		projectDetails.setProjectName("project-1");
		workspace.setProjectDetails(projectDetails);
		doReturn(workspace).when(workspaceService).findByWorkspaceId("workspace-1");
		doReturn(workspace).when(workspaceService).getById("creator", "workspace-1");
		userStore.setPatCodeSpaceProjectNames(List.of("project-1"));

		ExternalCodespaceService externalCodespaceService = new ExternalCodespaceServiceImpl(workspaceService,
				workspaceController, buildDeployController, deploymentStatusSseController);
		controller = new ExternalCodespaceController(externalCodespaceService, userStore);
	}

	@Test
	void stagingTokenCannotDeployToProduction() throws Exception {
		userStore.setPatPermissions(List.of(PatPermissions.DEPLOY_STAGING));
		ManageDeployRequestDto request = requestWithTarget("prod");

		ResponseEntity<?> response = controller.deployCodespace("workspace-1", request);

		assertEquals(403, response.getStatusCodeValue());
		verify(workspaceController, never()).deployWorkspaceProject("workspace-1", request);
	}

	@Test
	void stagingTokenCanDelegateStagingDeployment() throws Exception {
		userStore.setPatPermissions(List.of(PatPermissions.DEPLOY_STAGING));
		ManageDeployRequestDto request = requestWithTarget("int");
		ResponseEntity<GenericMessage> expected = ResponseEntity.ok(new GenericMessage("ok"));
		doReturn(expected).when(workspaceController).deployWorkspaceProject("workspace-1", request);

		ResponseEntity<?> response = controller.deployCodespace("workspace-1", request);

		assertEquals(expected, response);
		verify(workspaceController).deployWorkspaceProject("workspace-1", request);
	}

	@Test
	void getCodespaceLogsDelegatesForAuthorizedProject() {
		userStore.setPatPermissions(List.of(PatPermissions.READ));
		LogsListResponseVO expected = new LogsListResponseVO();
		expected.setSuccess("SUCCESS");
		doReturn(ResponseEntity.ok(expected)).when(buildDeployController).getBuildLogsByProjectName("project-1");

		ResponseEntity<?> response = controller.getCodespaceLogs("workspace-1");

		assertEquals(200, response.getStatusCodeValue());
		assertEquals(expected, response.getBody());
		verify(buildDeployController).getBuildLogsByProjectName("project-1");
	}

	@Test
	void getCodespaceLogsForbiddenWhenProjectNotInPatScope() {
		userStore.setPatPermissions(List.of(PatPermissions.READ));
		userStore.setPatCodeSpaceProjectNames(List.of("some-other-project"));

		ResponseEntity<?> response = controller.getCodespaceLogs("workspace-1");

		assertEquals(403, response.getStatusCodeValue());
		verify(buildDeployController, never()).getBuildLogsByProjectName("project-1");
	}

	@Test
	void getCodespaceLogsNotFoundWhenWorkspaceMissing() {
		userStore.setPatPermissions(List.of(PatPermissions.READ));

		ResponseEntity<?> response = controller.getCodespaceLogs("missing-workspace");

		assertEquals(404, response.getStatusCodeValue());
		verify(buildDeployController, never()).getBuildLogsByProjectName("project-1");
	}

	@Test
	void getDeploymentStatusDelegatesForAuthorizedProject() {
		userStore.setPatPermissions(List.of(PatPermissions.READ));
		Map<String, Object> expected = new HashMap<>();
		expected.put("currentStatus", "DEPLOYED");
		doReturn(expected).when(deploymentStatusSseController).getDeploymentStatusData("project-1", "int");

		ResponseEntity<?> response = controller.getDeploymentStatus("workspace-1", "int");

		assertEquals(200, response.getStatusCodeValue());
		assertEquals(expected, response.getBody());
		verify(deploymentStatusSseController).getDeploymentStatusData("project-1", "int");
	}

	@Test
	void getDeploymentStatusRejectsUnknownEnvironment() {
		userStore.setPatPermissions(List.of(PatPermissions.READ));

		ResponseEntity<?> response = controller.getDeploymentStatus("workspace-1", "staging");

		assertEquals(400, response.getStatusCodeValue());
		verify(deploymentStatusSseController, never()).getDeploymentStatusData("project-1", "staging");
	}

	@Test
	void getDeploymentStatusForbiddenWhenProjectNotInPatScope() {
		userStore.setPatPermissions(List.of(PatPermissions.READ));
		userStore.setPatCodeSpaceProjectNames(List.of("some-other-project"));

		ResponseEntity<?> response = controller.getDeploymentStatus("workspace-1", "int");

		assertEquals(403, response.getStatusCodeValue());
		verify(deploymentStatusSseController, never()).getDeploymentStatusData("project-1", "int");
	}

	@Test
	void deleteCodespaceBuildVersionDeniedWithoutManagePermission() {
		userStore.setPatPermissions(List.of(PatPermissions.READ));

		ResponseEntity<?> response = controller.deleteCodespaceBuildVersion("workspace-1", "int-1");

		assertEquals(403, response.getStatusCodeValue());
		verify(buildDeployController, never()).deleteBuild("project-1", "int-1");
	}

	@Test
	void deleteCodespaceBuildVersionDelegatesWithManagePermission() {
		userStore.setPatPermissions(List.of(PatPermissions.MANAGE_BUILDS));
		GenericMessage expected = new GenericMessage("ok");
		doReturn(ResponseEntity.ok(expected)).when(buildDeployController).deleteBuild("project-1", "int-1");

		ResponseEntity<?> response = controller.deleteCodespaceBuildVersion("workspace-1", "int-1");

		assertEquals(200, response.getStatusCodeValue());
		assertEquals(expected, response.getBody());
		verify(buildDeployController).deleteBuild("project-1", "int-1");
	}

	@Test
	void deleteCodespaceBuildVersionForbiddenWhenProjectNotInPatScope() {
		userStore.setPatPermissions(List.of(PatPermissions.MANAGE_BUILDS));
		userStore.setPatCodeSpaceProjectNames(List.of("some-other-project"));

		ResponseEntity<?> response = controller.deleteCodespaceBuildVersion("workspace-1", "int-1");

		assertEquals(403, response.getStatusCodeValue());
		verify(buildDeployController, never()).deleteBuild("project-1", "int-1");
	}

	private ManageDeployRequestDto requestWithTarget(String target) throws Exception {
		ManageDeployRequestDto request = mock(ManageDeployRequestDto.class);
		Method getter = ManageDeployRequestDto.class.getMethod("getTargetEnvironment");
		Object value = Arrays.stream(getter.getReturnType().getEnumConstants())
				.filter(candidate -> ((Enum<?>) candidate).name().equalsIgnoreCase(target))
				.findFirst().orElseThrow();
		doReturn(value).when(request).getTargetEnvironment();
		return request;
	}
}

package com.daimler.data.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.daimler.data.application.auth.UserStore;
import com.daimler.data.dto.workspace.CodespaceProjectAdminEligibilityVO;
import com.daimler.data.dto.workspace.CreatedByVO;
import com.daimler.data.service.workspace.WorkspaceService;

@ExtendWith(MockitoExtension.class)
class WorkspaceControllerTest {

	@Mock
	private WorkspaceService service;

	@Mock
	private UserStore userStore;

	@InjectMocks
	private WorkspaceController controller;

	@Test
	void missingUserIsForbiddenWithoutCheckingEligibility() {
		ResponseEntity<CodespaceProjectAdminEligibilityVO> response =
				controller.getCodespaceProjectAdminEligibility();

		assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
		assertNull(response.getBody());
		verifyNoInteractions(service);
	}

	@Test
	void projectOwnerOrAdminReceivesTrueEligibility() {
		CreatedByVO user = new CreatedByVO();
		user.setId("alice");
		when(userStore.getUserInfo()).thenReturn(new UserStore.UserInfo());
		when(userStore.getVO()).thenReturn(user);
		when(service.isProjectOwnerOrAdmin("alice")).thenReturn(true);

		ResponseEntity<CodespaceProjectAdminEligibilityVO> response =
				controller.getCodespaceProjectAdminEligibility();

		assertEquals(HttpStatus.OK, response.getStatusCode());
		assertTrue(response.getBody().isIsProjectOwnerOrAdmin());
		verify(service).isProjectOwnerOrAdmin("alice");
	}

	@Test
	void nonOwnerAndAdminReceivesFalseEligibility() {
		CreatedByVO user = new CreatedByVO();
		user.setId("alice");
		when(userStore.getUserInfo()).thenReturn(new UserStore.UserInfo());
		when(userStore.getVO()).thenReturn(user);
		when(service.isProjectOwnerOrAdmin("alice")).thenReturn(false);

		ResponseEntity<CodespaceProjectAdminEligibilityVO> response =
				controller.getCodespaceProjectAdminEligibility();

		assertEquals(HttpStatus.OK, response.getStatusCode());
		assertFalse(response.getBody().isIsProjectOwnerOrAdmin());
		verify(service).isProjectOwnerOrAdmin("alice");
	}

	@Test
	void workspaceOwnerUsesGrafanaStatusFromOtherWorkspaces() throws Exception {
		com.daimler.data.db.repo.workspace.WorkspaceRepository repository =
				org.mockito.Mockito.mock(com.daimler.data.db.repo.workspace.WorkspaceRepository.class);
		when(repository.isGrafanaOnboarded("alice", "alice@example.com")).thenReturn(true);
		com.daimler.data.assembler.WorkspaceAssembler assembler = new com.daimler.data.assembler.WorkspaceAssembler();
		java.lang.reflect.Field field = assembler.getClass().getDeclaredField("workspaceRepository");
		field.setAccessible(true);
		field.set(assembler, repository);
		com.daimler.data.db.json.UserInfo owner = new com.daimler.data.db.json.UserInfo();
		owner.setId("ALICE");
		owner.setEmail(" Alice@Example.com ");
		owner.setIsGrafanaOnboarded(false);
		com.daimler.data.db.json.CodeServerWorkspace data = new com.daimler.data.db.json.CodeServerWorkspace();
		data.setWorkspaceOwner(owner);
		assertTrue(assembler.toVo(new com.daimler.data.db.entities.CodeServerWorkspaceNsql("ws", data))
				.getWorkspaceOwner().isIsGrafanaOnboarded());
	}

	@Test
	void onboardingSynchronizesWorkspaceCopiesByUserId() throws Exception {
		com.daimler.data.service.workspace.BaseWorkspaceService workspaceService =
				new com.daimler.data.service.workspace.BaseWorkspaceService();
		com.daimler.data.db.repo.workspace.WorkspaceRepository repository =
				org.mockito.Mockito.mock(com.daimler.data.db.repo.workspace.WorkspaceRepository.class);
		java.lang.reflect.Field field = workspaceService.getClass().getDeclaredField("jpaRepo");
		field.setAccessible(true);
		field.set(workspaceService, repository);
		com.daimler.data.db.json.UserInfo known = new com.daimler.data.db.json.UserInfo();
		known.setId("ALICE");
		known.setIsGrafanaOnboarded(true);
		com.daimler.data.db.json.UserInfo stale = new com.daimler.data.db.json.UserInfo();
		stale.setId("alice");
		stale.setIsGrafanaOnboarded(false);
		com.daimler.data.db.json.CodeServerWorkspace first = new com.daimler.data.db.json.CodeServerWorkspace();
		first.setWorkspaceOwner(known);
		com.daimler.data.db.json.CodeServerWorkspace second = new com.daimler.data.db.json.CodeServerWorkspace();
		second.setWorkspaceOwner(stale);
		com.daimler.data.db.entities.CodeServerWorkspaceNsql staleEntity =
				new com.daimler.data.db.entities.CodeServerWorkspaceNsql("2", second);
		java.lang.reflect.Method method = workspaceService.getClass().getDeclaredMethod(
				"updateGrafanaOnboardingFlags", com.daimler.data.dto.GrafanaDashboardResponse.class, java.util.List.class);
		method.setAccessible(true);
		method.invoke(workspaceService, null, java.util.List.of(
				new com.daimler.data.db.entities.CodeServerWorkspaceNsql("1", first), staleEntity));
		assertTrue(stale.getIsGrafanaOnboarded());
		verify(repository).saveAllAndFlush(java.util.List.of(staleEntity));
	}

	@Test
	void onboardingSynchronizesKnownFalseStatusAcrossWorkspaceCopies() throws Exception {
		com.daimler.data.service.workspace.BaseWorkspaceService workspaceService =
				new com.daimler.data.service.workspace.BaseWorkspaceService();
		com.daimler.data.db.repo.workspace.WorkspaceRepository repository =
				org.mockito.Mockito.mock(com.daimler.data.db.repo.workspace.WorkspaceRepository.class);
		java.lang.reflect.Field field = workspaceService.getClass().getDeclaredField("jpaRepo");
		field.setAccessible(true);
		field.set(workspaceService, repository);
		com.daimler.data.db.json.UserInfo knownFalse = new com.daimler.data.db.json.UserInfo();
		knownFalse.setId("ALICE");
		knownFalse.setIsGrafanaOnboarded(false);
		com.daimler.data.db.json.UserInfo missingStatus = new com.daimler.data.db.json.UserInfo();
		missingStatus.setId("alice");
		com.daimler.data.db.json.CodeServerWorkspace knownWorkspace = new com.daimler.data.db.json.CodeServerWorkspace();
		knownWorkspace.setWorkspaceOwner(knownFalse);
		com.daimler.data.db.json.CodeServerWorkspace staleWorkspace = new com.daimler.data.db.json.CodeServerWorkspace();
		staleWorkspace.setWorkspaceOwner(missingStatus);
		com.daimler.data.db.entities.CodeServerWorkspaceNsql staleEntity =
				new com.daimler.data.db.entities.CodeServerWorkspaceNsql("2", staleWorkspace);
		java.lang.reflect.Method method = workspaceService.getClass().getDeclaredMethod(
				"updateGrafanaOnboardingFlags", com.daimler.data.dto.GrafanaDashboardResponse.class, java.util.List.class);
		method.setAccessible(true);

		method.invoke(workspaceService, null, java.util.List.of(
				new com.daimler.data.db.entities.CodeServerWorkspaceNsql("1", knownWorkspace), staleEntity));

		assertFalse(missingStatus.getIsGrafanaOnboarded());
		verify(repository).saveAllAndFlush(java.util.List.of(staleEntity));
	}

	@Test
	void collaboratorStatusSynchronizesOwnerAndExplicitNegativeClearsBoth() throws Exception {
		com.daimler.data.service.workspace.BaseWorkspaceService workspaceService =
				new com.daimler.data.service.workspace.BaseWorkspaceService();
		com.daimler.data.db.repo.workspace.WorkspaceRepository repository =
				org.mockito.Mockito.mock(com.daimler.data.db.repo.workspace.WorkspaceRepository.class);
		java.lang.reflect.Field field = workspaceService.getClass().getDeclaredField("jpaRepo");
		field.setAccessible(true);
		field.set(workspaceService, repository);
		com.daimler.data.db.json.UserInfo owner = new com.daimler.data.db.json.UserInfo();
		owner.setId("ALICE");
		owner.setEmail("alice@example.com");
		owner.setIsGrafanaOnboarded(false);
		com.daimler.data.db.json.UserInfo collaborator = new com.daimler.data.db.json.UserInfo();
		collaborator.setId("alice");
		collaborator.setEmail("alice@example.com");
		collaborator.setIsGrafanaOnboarded(true);
		com.daimler.data.db.json.CodeServerProjectDetails project = new com.daimler.data.db.json.CodeServerProjectDetails();
		project.setProjectCollaborators(java.util.List.of(collaborator));
		com.daimler.data.db.json.CodeServerWorkspace data = new com.daimler.data.db.json.CodeServerWorkspace();
		data.setWorkspaceOwner(owner);
		data.setProjectDetails(project);
		com.daimler.data.db.entities.CodeServerWorkspaceNsql entity =
				new com.daimler.data.db.entities.CodeServerWorkspaceNsql("ws", data);
		java.lang.reflect.Method method = workspaceService.getClass().getDeclaredMethod(
				"updateGrafanaOnboardingFlags", com.daimler.data.dto.GrafanaDashboardResponse.class, java.util.List.class);
		method.setAccessible(true);
		method.invoke(workspaceService, null, java.util.List.of(entity));
		assertTrue(owner.getIsGrafanaOnboarded());
		com.daimler.data.dto.GrafanaDashboardResponse response = new com.daimler.data.dto.GrafanaDashboardResponse();
		response.setNotOnboardedUsers(java.util.List.of("ALICE@example.com"));
		method.invoke(workspaceService, response, java.util.List.of(entity));
		assertFalse(owner.getIsGrafanaOnboarded());
		assertFalse(collaborator.getIsGrafanaOnboarded());
	}
}

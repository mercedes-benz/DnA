package com.daimler.data.service.catalogManagement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.HttpClientErrorException;

import com.daimler.data.application.client.FabricWorkspaceClient;
import com.daimler.data.application.client.UiLiciousClient;
import com.daimler.data.db.entities.DdxMirroredCatalogProductNsql;
import com.daimler.data.db.repo.ddxMirroredCatalogProduct.DdxMirroredCatalogProductCustomRepository;
import com.daimler.data.db.repo.ddxMirroredCatalogProduct.DdxMirroredCatalogProductRepository;
import com.daimler.data.dto.fabric.NetworkConnectionResponseDto;
import com.daimler.data.dto.fabricCatalogManagement.CreateMirroredCatalogRequestVO;
import com.daimler.data.util.ConstantsUtility;

@ExtendWith(MockitoExtension.class)
class BaseFabricCatalogManagementServiceTest {
    private static final String DATA_PRODUCT_NAME = "data-product";
    private static final String STORAGE_URL = "https://account.dfs.core.windows.net/container";
    private static final String CONNECTION_NAME = "ADA_Central_account_container";
    private static final String CONNECTION_ID = "connection-id";

    @Mock
    private FabricWorkspaceClient fabricWorkspaceClient;
    @Mock
    private UiLiciousClient uiLiciousClient;
    @Mock
    private DdxMirroredCatalogProductCustomRepository mirroredCatalogCustomRepo;
    @Mock
    private DdxMirroredCatalogProductRepository mirroredCatalogRepo;
    @InjectMocks
    private BaseFabricCatalogManagementService service;

    private CreateMirroredCatalogRequestVO request;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "supportedRegion", "eu");
        ReflectionTestUtils.setField(service, "centralConnectionName", "central-connection");
        ReflectionTestUtils.setField(service, "centralWorkspaceId", "workspace-id");
        ReflectionTestUtils.setField(service, "centralWorkspaceName", "workspace");
        request = new CreateMirroredCatalogRequestVO();
        request.setDataProductName(DATA_PRODUCT_NAME);
        request.setRegion("eu");
        request.setStorageAccountUrl(STORAGE_URL);
        request.setCatalogName("catalog");
        request.setSchemaName("schema");
        request.setDdxGroup("ddx-group");
        request.setDdxCorrelationId("correlation-id");
        request.setFullSchema(true);
    }

    @Test
    void rejectsDuplicateDataProductNameBeforeProvisioning() {
        when(mirroredCatalogCustomRepo.findByCatalogName(DATA_PRODUCT_NAME))
                .thenReturn(Optional.of(new DdxMirroredCatalogProductNsql()));

        RuntimeException exception = assertThrows(RuntimeException.class, () -> service.createMirroredCatalog(request));

        assertInstanceOf(HttpClientErrorException.Conflict.class, exception.getCause());
        assertEquals("Mirrored catalog already exists for data product: " + DATA_PRODUCT_NAME, exception.getMessage());
        verifyNoInteractions(fabricWorkspaceClient, uiLiciousClient, mirroredCatalogRepo);
    }

    @Test
    void reusesAndSavesExistingConnectionWithoutGrantingPermission() {
        when(mirroredCatalogCustomRepo.findByCatalogName(DATA_PRODUCT_NAME)).thenReturn(Optional.empty());
        when(mirroredCatalogCustomRepo.findByStorageAccountUrl(STORAGE_URL)).thenReturn(Optional.empty());
        NetworkConnectionResponseDto existing = new NetworkConnectionResponseDto();
        existing.setDisplayName(CONNECTION_NAME);
        existing.setId(CONNECTION_ID);
        existing.setExisting(true);
        when(fabricWorkspaceClient.createNetworkConnectionName(STORAGE_URL)).thenReturn(existing);
        when(uiLiciousClient.createMirroredCatalog(DATA_PRODUCT_NAME, "catalog", "schema", "ddx-group",
                "central-connection", "workspace-id", "workspace", CONNECTION_NAME, null, true))
                .thenReturn(new HashMap<>(Map.of("catalogStatus", ConstantsUtility.MIRRORED_CATALOG_IN_PROGRESS)));

        service.createMirroredCatalog(request);

        verify(fabricWorkspaceClient, never()).grantPermissionToNetworkConnection(anyString());
        ArgumentCaptor<DdxMirroredCatalogProductNsql> saved = ArgumentCaptor.forClass(DdxMirroredCatalogProductNsql.class);
        verify(mirroredCatalogRepo).save(saved.capture());
        assertEquals(CONNECTION_NAME, saved.getValue().getData().getNetworkConnectionName());
        assertEquals(CONNECTION_ID, saved.getValue().getData().getNetworkConnectionId());
    }
}

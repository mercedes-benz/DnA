package com.daimler.data.controller;

import java.util.List;
import java.util.ArrayList;
import java.util.Collections;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.web.server.ResponseStatusException;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.HttpClientErrorException;
import org.openmetadata.client.model.*;

import com.daimler.data.api.fabricCatalogManagement.FabricCatalogManagementApi;
import com.daimler.data.application.auth.UserStore;
import com.daimler.data.application.client.FabricWorkspaceClient;
import com.daimler.data.application.client.OpenMetadataClient;
import com.daimler.data.controller.exceptions.DDXGroupsResponseMessage;
import com.daimler.data.controller.exceptions.EntityNotFoundException;
import com.daimler.data.controller.exceptions.GenericMessage;
import com.daimler.data.controller.exceptions.MessageDescription;
import com.daimler.data.controller.exceptions.MirroredCatalogException;
import com.daimler.data.db.entities.FabricCatalogMetadataNsql;
import com.daimler.data.db.json.catalogManangement.FabricCatalogMetadata;
import com.daimler.data.db.json.catalogManangement.FabricCatalogMetadataDetails;
import com.daimler.data.db.repo.catalogManagement.FabricCatalogManagementCustomRepository;
import com.daimler.data.dto.fabricCatalogManagement.FabricCatalogMetadataVO;
import com.daimler.data.dto.fabricCatalogManagement.LakehouseObjectsResponseVO;
import com.daimler.data.dto.fabricCatalogManagement.PublishCatalogResponseVO;
import com.daimler.data.dto.fabricCatalogManagement.PublishCatalogRequestVO;
import com.daimler.data.dto.fabricCatalogManagement.TableMismatchResponseVO;
import com.daimler.data.dto.fabricCatalogManagement.LegalEntitiesResponseVO;
import com.daimler.data.dto.fabricCatalogManagement.UpdateDDXGroupsRequestVO;
import com.daimler.data.dto.fabricCatalogManagement.GroupStatusResponseVO;
import com.daimler.data.dto.fabricCatalogManagement.CreateMirroredCatalogRequestVO;
import com.daimler.data.dto.fabricCatalogManagement.MirroredCatalogResponseVO;
import com.daimler.data.dto.fabricCatalogManagement.MirroredCatalogErrorResponseVO;
import com.daimler.data.dto.fabricCatalogManagement.MirroredCatalogStatusRequestVO;
import com.daimler.data.dto.fabricCatalogManagement.UpdateMirroredCatalogStatusRequestVO;
import com.daimler.data.dto.fabricCatalogManagement.GroupResponseVO;
import com.daimler.data.dto.fabricWorkspace.CreatedByVO;
import com.daimler.data.dto.fabricWorkspace.FabricLakehouseVO;
import com.daimler.data.dto.fabricWorkspace.FabricWorkspaceVO;
import com.daimler.data.service.catalogManagement.BaseFabricCatalogManagementService;
import com.daimler.data.service.catalogManagement.FabricCatalogManagementService;
import com.daimler.data.service.fabric.FabricWorkspaceService;
import com.daimler.data.util.ConstantsUtility;
import com.daimler.data.util.FabricWorkspaceUtility;
import com.daimler.data.util.Validator;

import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import io.swagger.annotations.ApiParam;
import io.swagger.annotations.ApiResponse;
import io.swagger.annotations.ApiResponses;
import lombok.extern.slf4j.Slf4j;

@RestController
@Api(value = "Fabric Catalog Management APIs")
@RequestMapping("/api/fabric-workspaces")
@Slf4j
public class FabricCatalogManagementController implements FabricCatalogManagementApi {

    @Autowired
    private UserStore userStore;

    @Autowired
    private FabricWorkspaceService fabricWorkspaceService;

    @Autowired
    private OpenMetadataClient openMetadataClient;

    @Autowired
    private FabricCatalogManagementService service;

    @Autowired
    private FabricCatalogManagementCustomRepository catalogCustomRepo;
    @Autowired 
    private FabricWorkspaceUtility utility;

    @Autowired
    private FabricWorkspaceClient fabricWorkspaceClient;

    @Override
     @ApiOperation(value = "Publish a new catalog.", nickname = "publishCatalogRequest", notes = "This endpoint will be used to publish a new fabric catalog.", response = PublishCatalogResponseVO.class, tags={ "fabric-catalog-management", })
    @ApiResponses(value = { 
        @ApiResponse(code = 201, message = "Returns message of success or failure ", response = PublishCatalogResponseVO.class),
        @ApiResponse(code = 400, message = "Bad Request", response = GenericMessage.class),
        @ApiResponse(code = 401, message = "Request does not have sufficient credentials."),
        @ApiResponse(code = 403, message = "Request is not authorized."),
        @ApiResponse(code = 405, message = "Method not allowed"),
        @ApiResponse(code = 500, message = "Internal error") })
    @RequestMapping(value = "/catalog/{workspaceId}/publish",
        produces = { "application/json" }, 
        consumes = { "application/json" },
        method = RequestMethod.POST)
    public ResponseEntity<PublishCatalogResponseVO> publishCatalogRequest(@ApiParam(value = "The ID of the workspace.",required=true) @PathVariable("workspaceId") String workspaceId,@ApiParam(value = "The catalog to publish." ,required=true )  @Valid @RequestBody PublishCatalogRequestVO publishCatalogRequest) {

        PublishCatalogResponseVO responseVO = new PublishCatalogResponseVO();

        FabricWorkspaceVO existingFabricWorkspace = fabricWorkspaceService
                .getById(workspaceId);
            
        if (existingFabricWorkspace == null
                || !workspaceId.equalsIgnoreCase(existingFabricWorkspace.getId())) {
            log.error("No Fabric Workspace found with id {}", workspaceId);
            return new ResponseEntity<>(null, HttpStatus.NOT_FOUND);
        }

        boolean hasExistingPublish = false;
        if (existingFabricWorkspace.getCdcPublishedLakeHouseDetails() != null) {
            hasExistingPublish = Boolean.TRUE.equals(
                    existingFabricWorkspace.getCdcPublishedLakeHouseDetails().isIsLakeHousesPublishedToCdc());
            log.info("Workspace has existing published lakehouse details: {}", hasExistingPublish);
        }
        
        if (!hasExistingPublish) {
            FabricCatalogMetadataNsql existingCatalog = catalogCustomRepo.findByServiceName(existingFabricWorkspace.getName()).orElse(null);
            if(existingCatalog != null && existingCatalog.getData() != null){
                 log.error("Catalog already exists for workspace name {}", existingFabricWorkspace.getName());
                return new ResponseEntity<>(null, HttpStatus.CONFLICT);
            }
        }
        CreatedByVO requestUser = this.userStore.getVO();
        String creatorId = existingFabricWorkspace.getCreatedBy().getId();

        if (!requestUser.getId().equalsIgnoreCase(creatorId)
                && !utility.hasProjectAdminAccess(requestUser.getId(), workspaceId)) {
            log.error(
                    "Fabric workspace {} {} doesnt belong to User or user not admin {} , Not authorized to publish catalog.",
                    workspaceId, existingFabricWorkspace.getName(), requestUser.getId());
            return new ResponseEntity<>(null, HttpStatus.FORBIDDEN);
        }

        try {

            openMetadataClient.getUserByFqn(requestUser.getId());
            responseVO = service.publishCatalogMetaData(publishCatalogRequest, existingFabricWorkspace, hasExistingPublish);
            GenericMessage responseMessage = responseVO.getResponses();
            if (("SUCCESS").equalsIgnoreCase(responseMessage.getSuccess())) {
                return new ResponseEntity<>(responseVO, HttpStatus.OK);
            } else if (("CONFLICT").equalsIgnoreCase(responseMessage.getSuccess())) {
                return new ResponseEntity<>(responseVO, HttpStatus.CONFLICT);
            } else {
                return new ResponseEntity<>(responseVO, HttpStatus.INTERNAL_SERVER_ERROR);
            }
        } catch (EntityNotFoundException e) {
             GenericMessage failedResponse = new GenericMessage();
			List<MessageDescription> messages = new ArrayList<>();
			MessageDescription message = new MessageDescription();
			message.setMessage("Failed to publish fabric workspace catalog : user didn't log in to cdc");
			messages.add(message);
			failedResponse.addErrors(message);
			failedResponse.setSuccess("FAILED");
            responseVO.setData(null);
			responseVO.setResponses(failedResponse);
			log.error("User:{} didnt logged into cdc {} ", userStore.getUserInfo().getId(), e.getMessage());
			return new ResponseEntity<>(responseVO, HttpStatus.BAD_REQUEST);
        } catch (Exception e) {
            GenericMessage failedResponse = new GenericMessage();
			List<MessageDescription> messages = new ArrayList<>();
			MessageDescription message = new MessageDescription();
            message.setMessage("Failed to publish fabric workspace catalog due to internal error: " + e.getMessage());
			messages.add(message);
			failedResponse.addErrors(message);
			failedResponse.setSuccess("FAILED");
            responseVO.setData(null);
			responseVO.setResponses(failedResponse);
            log.error("Exception occurred while publishing fabric workspace catalog", e);
			return new ResponseEntity<>(responseVO, HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @Override
   @ApiOperation(value = "Get catalog by service name.", nickname = "getCatalogByServiceName", notes = "This endpoint will be used to retrieve a fabric catalog by its service name.", response = PublishCatalogResponseVO.class, tags={ "fabric-catalog-management", })
    @ApiResponses(value = { 
        @ApiResponse(code = 200, message = "Returns message of success or failure", response = PublishCatalogResponseVO.class),
        @ApiResponse(code = 204, message = "Fetch complete, no content found."),
        @ApiResponse(code = 400, message = "Bad request."),
        @ApiResponse(code = 401, message = "Request does not have sufficient credentials."),
        @ApiResponse(code = 403, message = "Request is not authorized."),
        @ApiResponse(code = 405, message = "Method not allowed"),
        @ApiResponse(code = 500, message = "Internal error") })
    @RequestMapping(value = "/catalog/{workspaceId}/{serviceName}",
        produces = { "application/json" }, 
        consumes = { "application/json" },
        method = RequestMethod.GET)
    public ResponseEntity<PublishCatalogResponseVO> getCatalogByServiceName(@ApiParam(value = "The ID of the workspace.",required=true) @PathVariable("workspaceId") String workspaceId,@ApiParam(value = "The name of the service.",required=true) @PathVariable("serviceName") String serviceName){
        PublishCatalogResponseVO catalogMetadata = new PublishCatalogResponseVO();
        
        try{

            FabricWorkspaceVO existingFabricWorkspace = fabricWorkspaceService
                .getById(workspaceId);
            
            if (existingFabricWorkspace == null
                    || !workspaceId.equalsIgnoreCase(existingFabricWorkspace.getId())) {
                log.error("No Fabric Workspace found with id {}", workspaceId);
                return new ResponseEntity<>(null, HttpStatus.NOT_FOUND);
            }

            CreatedByVO requestUser = this.userStore.getVO();
            String creatorId = existingFabricWorkspace.getCreatedBy().getId();

            if (!requestUser.getId().equalsIgnoreCase(creatorId)
                    && !utility.hasProjectAdminAccess(requestUser.getId(), workspaceId)) {
                log.error(
                        "Fabric workspace {} {} doesnt belong to User or user not admin {} , Not authorized to publish catalog.",
                        workspaceId, existingFabricWorkspace.getName(), requestUser.getId());
                return new ResponseEntity<>(null, HttpStatus.FORBIDDEN);
            }

            catalogMetadata = service.getCatalogMetadata(serviceName, existingFabricWorkspace);
            if (catalogMetadata != null) {
                return new ResponseEntity<>(catalogMetadata, HttpStatus.OK);
            } else {
                return new ResponseEntity<>(HttpStatus.NOT_FOUND);
            }
        } catch (EntityNotFoundException e) {
            log.error("Service:{} not found in cdc", serviceName);
            return new ResponseEntity<>(HttpStatus.NOT_FOUND);
        } catch (Exception e) {
            log.error("Error occurred while fetching catalog metadata: {}", e.getMessage());
            return new ResponseEntity<>(HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @Override
    @ApiOperation(value = "update Published catalog.", nickname = "updatePublishedCatalogRequest", notes = "This endpoint will be used to update published fabric catalog.", response = PublishCatalogResponseVO.class, tags={ "fabric-catalog-management", })
    @ApiResponses(value = { 
        @ApiResponse(code = 201, message = "Returns message of success or failure ", response = PublishCatalogResponseVO.class),
        @ApiResponse(code = 400, message = "Bad Request", response = GenericMessage.class),
        @ApiResponse(code = 401, message = "Request does not have sufficient credentials."),
        @ApiResponse(code = 403, message = "Request is not authorized."),
        @ApiResponse(code = 405, message = "Method not allowed"),
        @ApiResponse(code = 500, message = "Internal error") })
    @RequestMapping(value = "/catalog/{workspaceId}/publish",
        produces = { "application/json" }, 
        consumes = { "application/json" },
        method = RequestMethod.PUT)
    public ResponseEntity<PublishCatalogResponseVO> updatePublishedCatalogRequest(@ApiParam(value = "The ID of the workspace.",required=true) @PathVariable("workspaceId") String workspaceId,@ApiParam(value = "The catalog to publish." ,required=true )  @Valid @RequestBody PublishCatalogRequestVO updateCatalogRequest){

        PublishCatalogResponseVO responseVO = new PublishCatalogResponseVO();

        FabricWorkspaceVO existingFabricWorkspace = fabricWorkspaceService
                .getById(workspaceId);
            
        if (existingFabricWorkspace == null
                || !workspaceId.equalsIgnoreCase(existingFabricWorkspace.getId())) {
            log.error("No Fabric Workspace found with id {}", workspaceId);
            return new ResponseEntity<>(null, HttpStatus.NOT_FOUND);
        }

        CreatedByVO requestUser = this.userStore.getVO();
        String creatorId = existingFabricWorkspace.getCreatedBy().getId();

        if (!requestUser.getId().equalsIgnoreCase(creatorId)
                && !userStore.getUserInfo().hasProjectAdminAccess(workspaceId)) {
            log.error(
                    "Fabric workspace {} {} doesnt belong to User or user not admin {} , Not authorized to publish catalog.",
                    workspaceId, existingFabricWorkspace.getName(), requestUser.getId());
            return new ResponseEntity<>(null, HttpStatus.FORBIDDEN);
        }

        try {

            openMetadataClient.getUserByFqn(requestUser.getId());
            responseVO = service.updateCatalogMetaData(updateCatalogRequest, existingFabricWorkspace);
            GenericMessage responseMessage = responseVO.getResponses();
            if (("SUCCESS").equalsIgnoreCase(responseMessage.getSuccess())) {
                return new ResponseEntity<>(responseVO, HttpStatus.OK);
            } else if (("CONFLICT").equalsIgnoreCase(responseMessage.getSuccess())) {
                return new ResponseEntity<>(responseVO, HttpStatus.CONFLICT);
            } else {
                return new ResponseEntity<>(responseVO, HttpStatus.INTERNAL_SERVER_ERROR);
            }
        } catch (EntityNotFoundException e) {
             GenericMessage failedResponse = new GenericMessage();
			List<MessageDescription> messages = new ArrayList<>();
			MessageDescription message = new MessageDescription();
			message.setMessage("Failed to publish fabric workspace catalog : user didn't log in to cdc");
			messages.add(message);
			failedResponse.addErrors(message);
			failedResponse.setSuccess("FAILED");
            responseVO.setData(null);
			responseVO.setResponses(failedResponse);
			log.error("User:{} didnt logged into cdc {} ", userStore.getUserInfo().getId(), e.getMessage());
			return new ResponseEntity<>(responseVO, HttpStatus.BAD_REQUEST);
        } catch (Exception e) {
            GenericMessage failedResponse = new GenericMessage();
			List<MessageDescription> messages = new ArrayList<>();
			MessageDescription message = new MessageDescription();
			message.setMessage("Failed to publish fabric workspace catalog due to internal error");
			messages.add(message);
			failedResponse.addErrors(message);
			failedResponse.setSuccess("FAILED");
            responseVO.setData(null);
			responseVO.setResponses(failedResponse);
			log.error("Exception occurred:{} while publishing fabric workspace catalog...", e.getMessage());
			return new ResponseEntity<>(responseVO, HttpStatus.INTERNAL_SERVER_ERROR);
        }

    }

    @ApiOperation(value = "get all the legal entities in the fabric", nickname = "getAllFabricLegalEntities", notes = "This endpoint will be used to get all the legal entites in the fabric.", response = List.class, tags={ "fabric-catalog-management", })
    @ApiResponses(value = { 
        @ApiResponse(code = 201, message = "Returns message of success or failure ", response = List.class),
        @ApiResponse(code = 400, message = "Bad Request", response = GenericMessage.class),
        @ApiResponse(code = 403, message = "Request is not authorized."),
        @ApiResponse(code = 405, message = "Method not allowed"),
        @ApiResponse(code = 500, message = "Internal error") })
    @RequestMapping(value = "/catalog/getLegalEntities",
        produces = { "application/json" },
        method = RequestMethod.GET)
    public ResponseEntity<List<LegalEntitiesResponseVO>> getAllFabricLegalEntities(@RequestParam String searchTerm){
        try{
            List<LegalEntitiesResponseVO> responseDtoList = this.service.getAllFabricLegalEntities(searchTerm);
            log.info(responseDtoList.size()+ ": legal entities have been featched from the Genesis for the query : "+ searchTerm);
            return new ResponseEntity<>(responseDtoList,HttpStatus.OK);
        } catch(Exception e){
            log.error("Error while featching the legal entetis");
            return new ResponseEntity<>(HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @Override
    @ApiOperation(value = "update groups from ddx.", nickname = "updateGroupsFromDDX", notes = "This endpoint will be used to update groups from ddx.", response = GenericMessage.class, tags={ "fabric-catalog-management", })
    @ApiResponses(value = { 
        @ApiResponse(code = 200, message = "Returns message of success or failure ", response = GenericMessage.class),
        @ApiResponse(code = 400, message = "Bad Request", response = GenericMessage.class),
        @ApiResponse(code = 401, message = "Request does not have sufficient credentials."),
        @ApiResponse(code = 403, message = "Request is not authorized."),
        @ApiResponse(code = 404, message = "Workspace, Lakehouse, or Group not found", response = GenericMessage.class),
        @ApiResponse(code = 405, message = "Method not allowed"),
        @ApiResponse(code = 500, message = "Internal error") })
    @RequestMapping(value = "/catalog/ddx/group-update/{ddxId}/{workspaceId}/{lakehouseId}",
        produces = { "application/json" }, 
        consumes = { "application/json" },
        method = RequestMethod.POST)
    public ResponseEntity<GenericMessage> updateGroupsFromDDX(@ApiParam(value = "The ID of DDX data product .",required=true) @PathVariable("ddxId") String ddxId,@ApiParam(value = "The ID of the workspace.",required=true) @PathVariable("workspaceId") String workspaceId,@ApiParam(value = "The ID of Lakehouse.",required=true) @PathVariable("lakehouseId") String lakehouseId,@ApiParam(value = "The groups update request from DDX." ,required=true )  @Valid @RequestBody UpdateDDXGroupsRequestVO updateDDXGroupsRequest){

        GenericMessage responseMessage = new DDXGroupsResponseMessage();
        // GenericMessage responseMessage = new GenericMessage();
        List<MessageDescription> errors = new ArrayList<>();
        List<MessageDescription> warnings = new ArrayList<>();

        String workspaceName = null;
        String lakehouseName = null;
        List<String> validGroupsList = new ArrayList<>();
        
        // Validate workspace exists using fabric_workspace_nsql table
        try {
            FabricWorkspaceVO existingWorkspace = fabricWorkspaceService.getById(workspaceId);
            if (existingWorkspace == null || !workspaceId.equals(existingWorkspace.getId())) {
                log.error("Workspace {} not found in database", workspaceId);
                MessageDescription error = new MessageDescription();
                error.setMessage("Workspace not found: " + workspaceId);
                errors.add(error);
                responseMessage.setErrors(errors);
                responseMessage.setWarnings(warnings);
                responseMessage.setSuccess("FAILED");
                return new ResponseEntity<>(responseMessage, HttpStatus.NOT_FOUND);
            }
            workspaceName = existingWorkspace.getName();

            // Validate lakehouse exists using lakehouses from workspace VO
            List<FabricLakehouseVO> lakehouses = existingWorkspace.getLakehouses();
            FabricLakehouseVO matchingLakehouse = null;
            if (lakehouses != null && !lakehouses.isEmpty()) {
                matchingLakehouse = lakehouses.stream()
                    .filter(lh -> lh != null && lakehouseId.equals(lh.getId()))
                    .findFirst().orElse(null);
            }
            if (matchingLakehouse == null) {
                log.error("Lakehouse {} not found in workspace {}", lakehouseId, workspaceId);
                MessageDescription error = new MessageDescription();
                error.setMessage("Lakehouse not found: " + lakehouseId + " in workspace: " + workspaceId);
                errors.add(error);
                responseMessage.setErrors(errors);
                responseMessage.setWarnings(warnings);
                responseMessage.setSuccess("FAILED");
                return new ResponseEntity<>(responseMessage, HttpStatus.NOT_FOUND);
            }
            lakehouseName = matchingLakehouse.getName();
        } catch (Exception e) {
            log.error("Error validating workspace {} or lakehouse {}: {}", workspaceId, lakehouseId, e.getMessage());
            MessageDescription error = new MessageDescription();
            error.setMessage("Error validating workspace/lakehouse: " + e.getMessage());
            errors.add(error);
            responseMessage.setErrors(errors);
            responseMessage.setWarnings(warnings);
            responseMessage.setSuccess("FAILED");
            return new ResponseEntity<>(responseMessage, HttpStatus.NOT_FOUND);
        }
        
        try {

        
            // Validate request
            if (updateDDXGroupsRequest == null || updateDDXGroupsRequest.getGroups() == null || updateDDXGroupsRequest.getGroups().isEmpty()) {
                log.error("Invalid request: groups list is empty or null");
                MessageDescription error = new MessageDescription();
                error.setMessage("Invalid request: groups list cannot be empty");
                errors.add(error);
                responseMessage.setErrors(errors);
                responseMessage.setWarnings(warnings);
                responseMessage.setSuccess("FAILED");
                return new ResponseEntity<>(responseMessage, HttpStatus.BAD_REQUEST);
            }

            int successCount = 0;
            int failureCount = 0;

            // Check if single group is null or empty - return 400 Bad Request
            if (updateDDXGroupsRequest.getGroups().size() == 1) {
                String singleGroup = updateDDXGroupsRequest.getGroups().get(0);
                if (singleGroup == null || singleGroup.trim().isEmpty()) {
                    MessageDescription error = new MessageDescription();
                    error.setMessage("Invalid request: group ID cannot be empty or null");
                    errors.add(error);
                    responseMessage.setErrors(errors);
                    responseMessage.setWarnings(warnings);
                    responseMessage.setSuccess("FAILED");
                    return new ResponseEntity<>(responseMessage, HttpStatus.BAD_REQUEST);
                }
            }

            // Process each group
            for (String groupId : updateDDXGroupsRequest.getGroups()) {
                if (groupId == null || groupId.trim().isEmpty()) {
                    MessageDescription warning = new MessageDescription();
                    warning.setMessage("Skipping empty or null group ID");
                    warnings.add(warning);
                    continue;
                }

                String trimmedGroupId = groupId.trim();

                // Validate group exists
                // try {
                //     if (!fabricWorkspaceClient.checkGroupExists(trimmedGroupId)) {
                //         failureCount++;
                //         MessageDescription error = new MessageDescription();
                //         error.setMessage("Group not found: " + trimmedGroupId);
                //         errors.add(error);
                //         log.error("Group {} not found", trimmedGroupId);
                //         continue;
                //     }
                // } catch (Exception e) {
                //     failureCount++;
                //     MessageDescription error = new MessageDescription();
                //     error.setMessage("Error validating group: " + trimmedGroupId + " - " + e.getMessage());
                //     errors.add(error);
                //     log.error("Error checking if group {} exists: {}", trimmedGroupId, e.getMessage());
                //     continue;
                // }

                // Role is hardcoded to "Viewer" - type field is only for identification
                // String role = "Viewer";
                validGroupsList.add(trimmedGroupId);

                // try {
                //     com.daimler.data.dto.fabric.RoleAssignmentResponseDto roleResponse = 
                //         fabricWorkspaceClient.assignRoleToWorkspace(workspaceId, trimmedGroupId, role);
                    
                //     if (roleResponse != null && roleResponse.getErrorCode() == null) {
                //         successCount++;
                //         log.info("Successfully assigned role {} to group {} for workspace {}", role, trimmedGroupId, workspaceId);
                //     } else {
                //         failureCount++;
                //         MessageDescription error = new MessageDescription();
                //         String errorMsg = String.format("Failed to assign role %s to group %s: %s", 
                //             role, trimmedGroupId, 
                //             roleResponse != null && roleResponse.getMessage() != null ? roleResponse.getMessage() : "Unknown error");
                //         error.setMessage(errorMsg);
                //         errors.add(error);
                //         log.error("Failed to assign role {} to group {} for workspace {}: {}", 
                //             role, trimmedGroupId, workspaceId, 
                //             roleResponse != null ? roleResponse.getMessage() : "Unknown error");
                //     }
                // } catch (Exception e) {
                //     failureCount++;
                //     MessageDescription error = new MessageDescription();
                //     error.setMessage(String.format("Exception while assigning role %s to group %s: %s", 
                //         role, trimmedGroupId, e.getMessage()));
                //     errors.add(error);
                //     log.error("Exception while assigning role {} to group {} for workspace {}: {}", 
                //         role, trimmedGroupId, workspaceId, e.getMessage(), e);
                // }
            }
            
            try{
                // adding workspace groups to lakehouse group in lakehouse service which will be used for granting access to lakehouse and its objects based on ddx groups
                log.info("Adding workspace groups to lakehouse group for workspace {}, lakehouse {} with groups {}", workspaceId, lakehouseId, updateDDXGroupsRequest.getGroups());
                service.addWorkspaceGropusToLakehouse(workspaceId, lakehouseId, workspaceName, lakehouseName, updateDDXGroupsRequest.getGroups(), ddxId);
                successCount++;
            }catch(Exception e){
                log.error("Exception while adding workspace groups to lakehouse group for workspace {}, lakehouse {}: {}", workspaceId, lakehouseId, e.getMessage(), e);
                MessageDescription error = new MessageDescription();
                error.setMessage(String.format("Exception while adding workspace groups to lakehouse group for workspace %s, lakehouse %s: %s", 
                    workspaceId, lakehouseId, e.getMessage()));
                errors.add(error);
            }

            // Prepare response
            if (errors.isEmpty() && successCount > 0) {
                responseMessage.setSuccess("SUCCESS");
                MessageDescription successMsg = new MessageDescription();
                // successMsg.setMessage(String.format("Successfully processed %d group(s)", successCount));
                // warnings.add(successMsg);
            } else if (successCount > 0 && failureCount > 0) {
                responseMessage.setSuccess("PARTIAL_SUCCESS");
                MessageDescription partialMsg = new MessageDescription();
                partialMsg.setMessage(String.format("Partially successful: %d succeeded, %d failed", successCount, failureCount));
                warnings.add(partialMsg);
            } else {
                responseMessage.setSuccess("FAILED");
            }

            responseMessage.setErrors(errors);
            responseMessage.setWarnings(warnings);

            // Return appropriate HTTP status
            if ("SUCCESS".equals(responseMessage.getSuccess())) {
                return new ResponseEntity<>(responseMessage, HttpStatus.OK);
            } else if ("PARTIAL_SUCCESS".equals(responseMessage.getSuccess())) {
                return new ResponseEntity<>(responseMessage, HttpStatus.MULTI_STATUS);
            } else if (!errors.isEmpty()) {
                // Return NOT_FOUND if we have specific validation errors
                return new ResponseEntity<>(responseMessage, HttpStatus.NOT_FOUND);
            } else {
                return new ResponseEntity<>(responseMessage, HttpStatus.INTERNAL_SERVER_ERROR);
            }

        } catch (IllegalArgumentException e) {
            log.error("Invalid argument in updateGroupsFromDDX for workspace {}: {}", workspaceId, e.getMessage());
            MessageDescription error = new MessageDescription();
            error.setMessage("Invalid argument: " + e.getMessage());
            errors.add(error);
            responseMessage.setErrors(errors);
            responseMessage.setWarnings(warnings);
            responseMessage.setSuccess("FAILED");
            return new ResponseEntity<>(responseMessage, HttpStatus.BAD_REQUEST);
        } catch (Exception e) {
            log.error("Unexpected error in updateGroupsFromDDX for workspace {}, lakehouse {}: {}", workspaceId, lakehouseId, e.getMessage(), e);
            MessageDescription error = new MessageDescription();
            error.setMessage("Unexpected error occurred: " + e.getMessage());
            errors.add(error);
            responseMessage.setErrors(errors);
            responseMessage.setWarnings(warnings);
            responseMessage.setSuccess("FAILED");
            return new ResponseEntity<>(responseMessage, HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @Override
    @ApiOperation(value = "get lakehouse objects.", nickname = "getLakehouseObjects", notes = "This endpoint will be used to get lakehouse objects.", response = LakehouseObjectsResponseVO.class, tags={ "fabric-catalog-management", })
    @ApiResponses(value = { 
        @ApiResponse(code = 201, message = "Returns message of success or failure ", response = LakehouseObjectsResponseVO.class),
        @ApiResponse(code = 400, message = "Bad Request", response = GenericMessage.class),
        @ApiResponse(code = 401, message = "Request does not have sufficient credentials."),
        @ApiResponse(code = 403, message = "Request is not authorized."),
        @ApiResponse(code = 405, message = "Method not allowed"),
        @ApiResponse(code = 500, message = "Internal error") })
    @RequestMapping(value = "/catalog/ddx/fabric-lakehouses/objects",
        produces = { "application/json" }, 
        consumes = { "application/json" },
        method = RequestMethod.GET)
    public ResponseEntity<LakehouseObjectsResponseVO> getLakehouseObjects(@NotNull @ApiParam(value = "The ID of the workspace.", required = true) @Valid @RequestParam(value = "workspaceId", required = true) String workspaceId,@NotNull @ApiParam(value = "The ID of Lakehouse.", required = true) @Valid @RequestParam(value = "lakehouseId", required = true) String lakehouseId,@ApiParam(value = "The name of schema.") @Valid @RequestParam(value = "schemaName", required = false) String schemaName){
        LakehouseObjectsResponseVO responseVO = new LakehouseObjectsResponseVO();
        try {
            responseVO = service.getLakehouseObjects(workspaceId, lakehouseId, schemaName);
            
            if (responseVO != null && responseVO.getResponseCode() != null) {
                try {
                    int statusCode = Integer.parseInt(responseVO.getResponseCode());
                    return new ResponseEntity<>(responseVO, HttpStatus.valueOf(statusCode));
                } catch (IllegalArgumentException e) {
                    log.warn("Invalid response code format: {}", responseVO.getResponseCode());
                    return new ResponseEntity<>(responseVO, HttpStatus.INTERNAL_SERVER_ERROR);
                }
            }
            
            return new ResponseEntity<>(responseVO, HttpStatus.OK);
        } catch (Exception e) {
            log.error("Exception occurred while fetching lakehouse objects: {}", e.getMessage());
            responseVO.setErrorMessage("Exception occurred while fetching lakehouse objects: " + e.getMessage());
            responseVO.setResponseCode(String.valueOf(HttpStatus.INTERNAL_SERVER_ERROR.value()));
            return new ResponseEntity<>(responseVO, HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @Override
    @ApiOperation(value = "Check table mismatch between Fabric and CDC.", nickname = "checkTableMismatch", notes = "Compares current Fabric lakehouse tables with published CDC metadata to detect mismatches.", response = TableMismatchResponseVO.class, tags={ "fabric-catalog-management", })
    @ApiResponses(value = { 
        @ApiResponse(code = 200, message = "Returns mismatch detection results", response = TableMismatchResponseVO.class),
        @ApiResponse(code = 400, message = "Bad Request", response = GenericMessage.class),
        @ApiResponse(code = 401, message = "Request does not have sufficient credentials."),
        @ApiResponse(code = 403, message = "Request is not authorized."),
        @ApiResponse(code = 404, message = "Catalog metadata not found."),
        @ApiResponse(code = 405, message = "Method not allowed"),
        @ApiResponse(code = 500, message = "Internal error") })
    @RequestMapping(value = "/catalog/{workspaceId}/check-mismatch",
        produces = { "application/json" }, 
        consumes = { "application/json" },
        method = RequestMethod.GET)
    public ResponseEntity<TableMismatchResponseVO> checkTableMismatch(
            @ApiParam(value = "The ID of the workspace.", required = true) @PathVariable("workspaceId") String workspaceId,
            @NotNull @ApiParam(value = "The ID of the lakehouse.", required = true) @Valid @RequestParam(value = "lakehouseId", required = true) String lakehouseId) {

        TableMismatchResponseVO responseVO = new TableMismatchResponseVO();

        try {
            FabricWorkspaceVO existingFabricWorkspace = fabricWorkspaceService.getById(workspaceId);

            if (existingFabricWorkspace == null
                    || !workspaceId.equalsIgnoreCase(existingFabricWorkspace.getId())) {
                log.error("No Fabric Workspace found with id {}", workspaceId);
                return new ResponseEntity<>(null, HttpStatus.NOT_FOUND);
            }

            CreatedByVO requestUser = this.userStore.getVO();
            String creatorId = existingFabricWorkspace.getCreatedBy().getId();

            if (!requestUser.getId().equalsIgnoreCase(creatorId)
                    && !utility.hasProjectAdminAccess(requestUser.getId(), workspaceId)) {
                log.error("User {} not authorized to check mismatch for workspace {}",
                        requestUser.getId(), workspaceId);
                return new ResponseEntity<>(null, HttpStatus.FORBIDDEN);
            }

            responseVO = service.checkTableMismatch(workspaceId, lakehouseId, existingFabricWorkspace.getName());

            GenericMessage responseMessage = responseVO.getResponses();
            if (responseMessage != null && "SUCCESS".equalsIgnoreCase(responseMessage.getSuccess())) {
                return new ResponseEntity<>(responseVO, HttpStatus.OK);
            } else {
                return new ResponseEntity<>(responseVO, HttpStatus.INTERNAL_SERVER_ERROR);
            }
        } catch (EntityNotFoundException e) {
            log.error("Catalog metadata not found for workspace {}: {}", workspaceId, e.getMessage());
            GenericMessage failedResponse = new GenericMessage();
            MessageDescription message = new MessageDescription();
            message.setMessage("Catalog metadata not found. Lakehouse may not have been published to CDC yet.");
            failedResponse.addErrors(message);
            failedResponse.setSuccess("NOT_FOUND");
            responseVO.setResponses(failedResponse);
            return new ResponseEntity<>(responseVO, HttpStatus.NOT_FOUND);
        } catch (Exception e) {
            log.error("Exception occurred while checking table mismatch: {}", e.getMessage());
            GenericMessage failedResponse = new GenericMessage();
            MessageDescription message = new MessageDescription();
            message.setMessage("Failed to check table mismatch: " + e.getMessage());
            failedResponse.addErrors(message);
            failedResponse.setSuccess("FAILED");
            responseVO.setResponses(failedResponse);
            return new ResponseEntity<>(responseVO, HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @Override
    @ApiOperation(value = "get the groups status which are request to add to the lakehouse.", nickname = "getGroupsAssignmentStatus", notes = "This endpoint will return the status of groups requested to be added to a lakehouse.", response = List.class, tags={ "fabric-catalog-management", })
    @ApiResponses(value = { 
        @ApiResponse(code = 200, message = "Returns list of group name and their status", response = List.class),
        @ApiResponse(code = 400, message = "Bad Request", response = GenericMessage.class),
        @ApiResponse(code = 401, message = "Request does not have sufficient credentials."),
        @ApiResponse(code = 403, message = "Request is not authorized."),
        @ApiResponse(code = 404, message = "Workspace, Lakehouse, or Group not found", response = GenericMessage.class),
        @ApiResponse(code = 405, message = "Method not allowed"),
        @ApiResponse(code = 500, message = "Internal error") })
    @RequestMapping(value = "/catalog/ddx/get-groups-status/{ddxId}/{workspaceId}/{lakehouseId}",
        produces = { "application/json" }, 
        consumes = { "application/json" },
        method = RequestMethod.GET)
    public ResponseEntity<List<GroupStatusResponseVO>> getGroupsAssignmentStatus(@ApiParam(value = "The ID of the DDX.", required = true) @PathVariable("ddxId") String ddxId, @ApiParam(value = "The ID of the workspace.", required = true) @PathVariable("workspaceId") String workspaceId, @ApiParam(value = "The ID of Lakehouse.", required = true) @PathVariable("lakehouseId") String lakehouseId, @ApiParam(value = "The groups name to get the status for.", required = true) @Valid @RequestBody UpdateDDXGroupsRequestVO updateDDXGroupsRequest) {
        List<GroupStatusResponseVO> groupStatusList = new ArrayList<>();

        String workspaceName = null;
        String lakehouseName = null;

        try {
            FabricWorkspaceVO existingWorkspace = fabricWorkspaceService.getById(workspaceId);
            if (existingWorkspace == null || !workspaceId.equals(existingWorkspace.getId())) {
                return new ResponseEntity<>(BaseFabricCatalogManagementService.buildGroupStatusListResponse(updateDDXGroupsRequest.getGroups(), ConstantsUtility.GROUPS_FAILED_CONSTANT), HttpStatus.NOT_FOUND);
            }
            workspaceName = existingWorkspace.getName();

            // Validate lakehouse from workspace VO
            List<FabricLakehouseVO> lakehouses = existingWorkspace.getLakehouses();
            FabricLakehouseVO matchingLakehouse = null;
            if (lakehouses != null && !lakehouses.isEmpty()) {
                matchingLakehouse = lakehouses.stream()
                    .filter(lh -> lh != null && lakehouseId.equals(lh.getId()))
                    .findFirst().orElse(null);
            }
            if (matchingLakehouse == null) {
                log.error("Lakehouse {} not found in workspace {}", lakehouseId, workspaceId);
                return new ResponseEntity<>(BaseFabricCatalogManagementService.buildGroupStatusListResponse(updateDDXGroupsRequest.getGroups(), ConstantsUtility.GROUPS_FAILED_CONSTANT), HttpStatus.NOT_FOUND);
            }
            lakehouseName = matchingLakehouse.getName();
        } catch (Exception e) {
            log.error("Error validating workspace {} or lakehouse {}: {}", workspaceId, lakehouseId, e.getMessage());
            return new ResponseEntity<>(BaseFabricCatalogManagementService.buildGroupStatusListResponse(updateDDXGroupsRequest.getGroups(), ConstantsUtility.GROUPS_FAILED_CONSTANT), HttpStatus.NOT_FOUND);
        }

        try{
            groupStatusList = service.getGroupsAssignmentStatus(workspaceName, workspaceId, lakehouseName, lakehouseId, updateDDXGroupsRequest.getGroups(), ddxId);
        } catch (IllegalArgumentException e) {
            log.error("Invalid argument in getGroupsAssignmentStatus for workspace {}, lakehouse {}: {}", workspaceId, lakehouseId, e.getMessage());
            return new ResponseEntity<>(BaseFabricCatalogManagementService.buildGroupStatusListResponse(updateDDXGroupsRequest.getGroups(), ConstantsUtility.GROUPS_FAILED_CONSTANT), HttpStatus.BAD_REQUEST);
        } catch (EntityNotFoundException e) {
            log.error("Error validating lakehouse {} in workspace {}: {}", lakehouseId, workspaceId, e.getMessage());
            MessageDescription error = new MessageDescription();
            return new ResponseEntity<>(BaseFabricCatalogManagementService.buildGroupStatusListResponse(updateDDXGroupsRequest.getGroups(), ConstantsUtility.GROUPS_FAILED_CONSTANT), HttpStatus.NOT_FOUND);
        } catch (Exception e) {
            log.error("Unexpected error in getGroupsAssignmentStatus for workspace {}, lakehouse {}: {}", workspaceId, lakehouseId, e.getMessage(), e);
            return new ResponseEntity<>(BaseFabricCatalogManagementService.buildGroupStatusListResponse(updateDDXGroupsRequest.getGroups(), ConstantsUtility.GROUPS_FAILED_CONSTANT), HttpStatus.INTERNAL_SERVER_ERROR);
        }
        return new ResponseEntity<>(groupStatusList, HttpStatus.OK);
    }

    @Override
    @ApiOperation(value = "Create Databricks Mirrored Catalog in Fabric central workspace.", nickname = "createMirroredCatalog", notes = "This endpoint will provision a Databricks Mirrored Catalog hosted in a Fabric central workspace, backed by an ADLS Gen2 storage account, and grant permissions to create Fabric shortcuts to a DDX group.", response = MirroredCatalogResponseVO.class, tags={ "fabric-catalog-management", })
    @ApiResponses(value = {
        @ApiResponse(code = 200, message = "Returns mirrored catalog creation response", response = MirroredCatalogResponseVO.class),
        @ApiResponse(code = 400, message = "Bad Request", response = MirroredCatalogErrorResponseVO.class),
        @ApiResponse(code = 401, message = "Request does not have sufficient credentials."),
        @ApiResponse(code = 403, message = "Storage access denied", response = MirroredCatalogErrorResponseVO.class),
        @ApiResponse(code = 404, message = "Databricks data product or DDX group not found", response = MirroredCatalogErrorResponseVO.class),
        @ApiResponse(code = 405, message = "Method not allowed"),
        @ApiResponse(code = 500, message = "Internal error", response = MirroredCatalogErrorResponseVO.class) })
    @RequestMapping(value = "/catalog/databricks/mirrored-catalog",
        produces = { "application/json" },
        consumes = { "application/json" },
        method = RequestMethod.POST)
    public ResponseEntity createMirroredCatalog(
            @ApiParam(value = "The mirrored catalog creation request.", required = true) @Valid @RequestBody CreateMirroredCatalogRequestVO createMirroredCatalogRequest) {
        try {
            String missingField = Validator.getMissingField(createMirroredCatalogRequest);  
  
            if (missingField != null) {  
                log.error("Missing required field in createMirroredCatalog request: {}", missingField);  
                MirroredCatalogErrorResponseVO errorResponse = new MirroredCatalogErrorResponseVO();
                errorResponse.setDdxCorrelationId(createMirroredCatalogRequest.getDdxCorrelationId());
                errorResponse.setStatus("error");
                errorResponse.setErrorCode(MirroredCatalogErrorResponseVO.ErrorCodeEnum.INVALID_REQUEST);
                errorResponse.setMessage("Missing required fields in request: "+ missingField );
                return new ResponseEntity<>(errorResponse, HttpStatus.BAD_REQUEST);
            }
            if (!createMirroredCatalogRequest.isFullSchema()
                    && (createMirroredCatalogRequest.getObjects() == null || createMirroredCatalogRequest.getObjects().isEmpty())) {
                log.error("Objects map is required when fullSchema is false");
                MirroredCatalogErrorResponseVO errorResponse = new MirroredCatalogErrorResponseVO();
                errorResponse.setDdxCorrelationId(createMirroredCatalogRequest.getDdxCorrelationId());
                errorResponse.setStatus("error");
                errorResponse.setErrorCode(MirroredCatalogErrorResponseVO.ErrorCodeEnum.INVALID_REQUEST);
                errorResponse.setMessage("Objects map is required when fullSchema is false");
                return new ResponseEntity<>(errorResponse, HttpStatus.BAD_REQUEST);
            }

            MirroredCatalogResponseVO response = service.createMirroredCatalog(createMirroredCatalogRequest);
            return new ResponseEntity<>(response, HttpStatus.OK);
        } catch (ResponseStatusException e) {
            log.error("Error creating mirrored catalog: {}", e.getMessage(), e);
            MirroredCatalogErrorResponseVO errorResponse = new MirroredCatalogErrorResponseVO();
            errorResponse.setDdxCorrelationId(createMirroredCatalogRequest.getDdxCorrelationId());
            errorResponse.setStatus("error");
            errorResponse.setErrorCode(MirroredCatalogErrorResponseVO.ErrorCodeEnum.STORAGE_ACCESS_DENIED);
            errorResponse.setMessage(e.getMessage());
            return new ResponseEntity<>(errorResponse, HttpStatus.FORBIDDEN);
        } catch (Exception e) {
            log.error("Error creating mirrored catalog: {}", e.getMessage(), e);
            MirroredCatalogErrorResponseVO errorResponse = new MirroredCatalogErrorResponseVO();
            errorResponse.setDdxCorrelationId(createMirroredCatalogRequest.getDdxCorrelationId());
            errorResponse.setStatus("error");
            errorResponse.setErrorCode(MirroredCatalogErrorResponseVO.ErrorCodeEnum.INTERNAL_ERROR);
            errorResponse.setMessage(e.getMessage());
            if(e.getCause() instanceof HttpClientErrorException.Conflict){
                return new ResponseEntity<>(errorResponse, HttpStatus.CONFLICT);
            }
            return new ResponseEntity<>(errorResponse, HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @Override
    @ApiOperation(value = "Get Databricks Mirrored Catalog status.", nickname = "getMirroredCatalogStatus", notes = "This endpoint will query the status of mirrored catalog creation and group permission assignment, update the DB, and return the current status.", response = MirroredCatalogResponseVO.class, tags={ "fabric-catalog-management", })
    @ApiResponses(value = {
        @ApiResponse(code = 200, message = "Returns mirrored catalog status response", response = MirroredCatalogResponseVO.class),
        @ApiResponse(code = 400, message = "Bad Request", response = MirroredCatalogErrorResponseVO.class),
        @ApiResponse(code = 401, message = "Request does not have sufficient credentials."),
        @ApiResponse(code = 404, message = "Mirrored catalog record not found", response = MirroredCatalogErrorResponseVO.class),
        @ApiResponse(code = 405, message = "Method not allowed"),
        @ApiResponse(code = 500, message = "Internal error", response = MirroredCatalogErrorResponseVO.class) })
    @RequestMapping(value = "/catalog/databricks/mirrored-catalog/status/{dataProductName}",
        produces = { "application/json" },
        method = RequestMethod.GET)
    public ResponseEntity getMirroredCatalogStatus(
            @ApiParam(value = "The name of the data product.", required = true) @PathVariable("dataProductName") String dataProductName) {
        try {
            if (dataProductName == null || dataProductName.isBlank()) {
                log.error("Missing required dataProductName in getMirroredCatalogStatus request");
                MirroredCatalogErrorResponseVO errorResponse = new MirroredCatalogErrorResponseVO();
                errorResponse.setStatus("error");
                errorResponse.setErrorCode(MirroredCatalogErrorResponseVO.ErrorCodeEnum.INVALID_REQUEST);
                errorResponse.setMessage("Missing required field: dataProductName");
                return new ResponseEntity<>(errorResponse, HttpStatus.BAD_REQUEST);
            }

            MirroredCatalogResponseVO response = service.getMirroredCatalogStatus(dataProductName);
            if (response == null) {
                MirroredCatalogErrorResponseVO errorResponse = new MirroredCatalogErrorResponseVO();
                errorResponse.setStatus("error");
                errorResponse.setErrorCode(MirroredCatalogErrorResponseVO.ErrorCodeEnum.DATABRICKS_DATAPRODUCT_NOT_FOUND);
                errorResponse.setMessage("No mirrored catalog record found for Data Product: " + dataProductName);
                return new ResponseEntity<>(errorResponse, HttpStatus.NOT_FOUND);
            }
            return new ResponseEntity<>(response, HttpStatus.OK);
        }catch (EntityNotFoundException e) {
            log.error("Error getting mirrored catalog status: {}", e.getMessage(), e);
            MirroredCatalogErrorResponseVO errorResponse = new MirroredCatalogErrorResponseVO();
            errorResponse.setStatus("error");
            errorResponse.setErrorCode(MirroredCatalogErrorResponseVO.ErrorCodeEnum.NOT_FOUND);
            errorResponse.setMessage( e.getMessage());
            return new ResponseEntity<>(errorResponse, HttpStatus.NOT_FOUND);
        }
         catch (Exception e) {
            log.error("Error getting mirrored catalog status: {}", e.getMessage(), e);
            MirroredCatalogErrorResponseVO errorResponse = new MirroredCatalogErrorResponseVO();
            if(e.getMessage().contains("in progress")){
                errorResponse.setStatus("IN_PROGRESS");
                errorResponse.setErrorCode(MirroredCatalogErrorResponseVO.ErrorCodeEnum.IN_PROGRESS);
                errorResponse.setMessage( e.getMessage());
                return new ResponseEntity<>(errorResponse, HttpStatus.OK);
            }
            errorResponse.setStatus("error");
            errorResponse.setErrorCode(MirroredCatalogErrorResponseVO.ErrorCodeEnum.INTERNAL_ERROR);
            errorResponse.setMessage( e.getMessage());
            return new ResponseEntity<>(errorResponse, HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @Override
    @ApiOperation(value = "Update Databricks Mirrored Catalog status (Uilicious callback).", nickname = "updateMirroredCatalogStatus", notes = "This endpoint is called by Uilicious to update the status of mirrored catalog creation and group permission assignment.", response = MirroredCatalogResponseVO.class, tags={ "fabric-catalog-management", })
    @ApiResponses(value = {
        @ApiResponse(code = 200, message = "Returns updated mirrored catalog status", response = MirroredCatalogResponseVO.class),
        @ApiResponse(code = 400, message = "Bad Request", response = MirroredCatalogErrorResponseVO.class),
        @ApiResponse(code = 404, message = "Mirrored catalog record not found", response = MirroredCatalogErrorResponseVO.class),
        @ApiResponse(code = 500, message = "Internal error", response = MirroredCatalogErrorResponseVO.class) })
    @RequestMapping(value = "/catalog/databricks/mirrored-catalog/update-status",
        produces = { "application/json" },
        consumes = { "application/json" },
        method = RequestMethod.PUT)
    public ResponseEntity updateMirroredCatalogStatus(
            @ApiParam(value = "The status update request from Uilicious.", required = true) @Valid @RequestBody UpdateMirroredCatalogStatusRequestVO updateRequest) {
        try {
            if (updateRequest.getMirroredCatalogId() == null || updateRequest.getMirroredCatalogId().isBlank()) {
                log.error("Missing required mirroredCatalogId in updateMirroredCatalogStatus request");
                MirroredCatalogErrorResponseVO errorResponse = new MirroredCatalogErrorResponseVO();
                errorResponse.setStatus("error");
                errorResponse.setErrorCode(MirroredCatalogErrorResponseVO.ErrorCodeEnum.INVALID_REQUEST);
                errorResponse.setMessage("Missing required field: mirroredCatalogId");
                return new ResponseEntity<>(errorResponse, HttpStatus.BAD_REQUEST);
            }

            if (updateRequest.getDdxGroupDetails() == null || updateRequest.getDdxGroupDetails().isEmpty()) {
                log.error("Missing required ddxGroupDetails in updateMirroredCatalogStatus request");
                MirroredCatalogErrorResponseVO errorResponse = new MirroredCatalogErrorResponseVO();
                errorResponse.setStatus("error");
                errorResponse.setErrorCode(MirroredCatalogErrorResponseVO.ErrorCodeEnum.INVALID_REQUEST);
                errorResponse.setMessage("Missing required field: ddxGroupDetails");
                return new ResponseEntity<>(errorResponse, HttpStatus.BAD_REQUEST);
            }

            MirroredCatalogResponseVO response = service.updateMirroredCatalogStatus(updateRequest);
            if (response == null) {
                MirroredCatalogErrorResponseVO errorResponse = new MirroredCatalogErrorResponseVO();
                errorResponse.setStatus("error");
                errorResponse.setErrorCode(MirroredCatalogErrorResponseVO.ErrorCodeEnum.DATABRICKS_DATAPRODUCT_NOT_FOUND);
                errorResponse.setMessage("No mirrored catalog record found for mirroredCatalogId: " + updateRequest.getMirroredCatalogId());
                return new ResponseEntity<>(errorResponse, HttpStatus.NOT_FOUND);
            }
            return new ResponseEntity<>(response, HttpStatus.OK);
        } catch (Exception e) {
            log.error("Error updating mirrored catalog status: {}", e.getMessage(), e);
            MirroredCatalogErrorResponseVO errorResponse = new MirroredCatalogErrorResponseVO();
            errorResponse.setStatus("error");
            errorResponse.setErrorCode(MirroredCatalogErrorResponseVO.ErrorCodeEnum.INTERNAL_ERROR);
            errorResponse.setMessage("Internal error: " + e.getMessage());
            return new ResponseEntity<>(errorResponse, HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

}

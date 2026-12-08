package com.daimler.data.controller;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.Objects;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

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
import com.daimler.data.api.fabricWorkspace.FabricWorkspacesApi;
import com.daimler.data.api.fabricWorkspace.LovsApi;
import com.daimler.data.application.auth.UserStore;
import com.daimler.data.application.auth.UserStore.UserInfo;
import com.daimler.data.application.client.AuthoriserClient;
import com.daimler.data.application.client.FabricCDCPushServiceClient;
import com.daimler.data.application.client.FabricWorkspaceClient;
import com.daimler.data.controller.exceptions.GenericMessage;
import com.daimler.data.controller.exceptions.MessageDescription;
import com.daimler.data.dto.adaProjects.ADAProjectDetailsCollectionVO;
import com.daimler.data.dto.azureKeyVault.KeyVaultResponseDto;
import com.daimler.data.dto.fabric.MicrosoftGroupDetailDto;
import com.daimler.data.dto.fabricWorkspace.AuthoriserRoleDetailsVO;
import com.daimler.data.dto.fabricWorkspace.AuthoriserRoleDetailsResponseVO;
import com.daimler.data.dto.fabricWorkspace.AliceRoleEligibilityVO;
import com.daimler.data.dto.fabricWorkspace.CreateRoleRequestVO;
import com.daimler.data.dto.fabricWorkspace.CreatedByVO;
import com.daimler.data.dto.fabricWorkspace.CustomGroupNameCollectionVO;
import com.daimler.data.dto.fabricWorkspace.FabricLakehouseCreateRequestVO;
import com.daimler.data.dto.fabricWorkspace.FabricShortcutsCollectionVO;
import com.daimler.data.dto.fabricWorkspace.FabricWorkspaceCreateRequestVO;
import com.daimler.data.dto.fabricWorkspace.FabricWorkspaceResponseVO;
import com.daimler.data.dto.fabricWorkspace.FabricWorkspaceRoleRequestVO;
import com.daimler.data.dto.fabricWorkspace.FabricWorkspaceUpdateRequestVO;
import com.daimler.data.dto.fabricWorkspace.FabricWorkspaceLovCollectionVO;
import com.daimler.data.dto.fabricWorkspace.FabricWorkspaceLovVO;
import com.daimler.data.dto.fabricWorkspace.FabricWorkspaceVO;
import com.daimler.data.dto.fabricWorkspace.FabricWorkspacesCollectionVO;
import com.daimler.data.dto.fabricWorkspace.KeyVaultCreateRequestVO;
import com.daimler.data.dto.fabricWorkspace.KeyVaultResponseVO;
import com.daimler.data.dto.fabricWorkspace.KeyVaultVO;
import com.daimler.data.dto.fabricWorkspace.KeyVaultCollectionVO;
import com.daimler.data.dto.fabricWorkspace.AzurePrincipalVO;
import com.daimler.data.dto.fabricWorkspace.LakehouseColumnCollectionResponseVO;
import com.daimler.data.dto.fabricWorkspace.LakehouseTableCollectionResponseVO;
import com.daimler.data.dto.fabricWorkspace.RolesVO;
import com.daimler.data.dto.fabricWorkspace.DnaRoleCollectionVO;
import com.daimler.data.dto.fabricWorkspace.EntraGroupResponseVO;
import com.daimler.data.dto.fabricWorkspace.ShortcutCreateRequestVO;
import com.daimler.data.dto.fabricWorkspace.ShortcutVO;
import com.daimler.data.service.fabric.FabricWorkspaceService;
import com.daimler.data.util.ConstantsUtility;
import com.daimler.data.util.FabricWorkspaceUtility;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import io.swagger.annotations.ApiParam;
import io.swagger.annotations.ApiResponse;
import io.swagger.annotations.ApiResponses;
import lombok.extern.slf4j.Slf4j;

@RestController
@Api(value = "Fabric APIs")
@RequestMapping("/api")
@Slf4j
public class FabricWorkspaceController implements FabricWorkspacesApi, LovsApi
{
	@Autowired
	private FabricWorkspaceService service;

	@Autowired
	private UserStore userStore;

	@Autowired
	private AuthoriserClient identityClient;

	@Autowired
	private FabricWorkspaceClient fabricWorkspaceClient;

	@Autowired
	private FabricCDCPushServiceClient fabricCDCPushServiceClient;

	@Autowired 
	private FabricWorkspaceUtility utility;
	
	@Autowired
	private com.daimler.data.service.azureKeyVault.AzureKeyVaultService keyVaultService;
	// @Autowired
	// private AzureKeyVaultService keyVaultService;

	@Value("${fabricWorkspaces.subgroupPrefix}")
	private String subgroupPrefix;
	
	@Value("${authoriser.applicationId}")
	private String applicationId;

	@Value("${aliceRoleAgreement.url}")
	private String aliceRoleAgreementUrl;
	
	@Override
	@ApiOperation(value = "Adds a new fabric workspace.", nickname = "create", notes = "Adds a new non existing workspace.", response = FabricWorkspaceResponseVO.class, tags={ "fabric-workspaces", })
    @ApiResponses(value = { 
        @ApiResponse(code = 201, message = "Returns message of succes or failure ", response = FabricWorkspaceResponseVO.class),
        @ApiResponse(code = 400, message = "Bad Request", response = GenericMessage.class),
        @ApiResponse(code = 401, message = "Request does not have sufficient credentials."),
        @ApiResponse(code = 403, message = "Request is not authorized."),
        @ApiResponse(code = 405, message = "Method not allowed"),
        @ApiResponse(code = 500, message = "Internal error") })
    @RequestMapping(value = "/fabric-workspaces",
        produces = { "application/json" }, 
        consumes = { "application/json" },
        method = RequestMethod.POST)
	public ResponseEntity<FabricWorkspaceResponseVO> create(@ApiParam(value = "Request Body that contains data required for creating a new workspace" ,required=true )  @Valid @RequestBody FabricWorkspaceCreateRequestVO workspaceCreateVO){
		FabricWorkspaceResponseVO responseVO = new FabricWorkspaceResponseVO();
		GenericMessage errorMessage = new GenericMessage();
		FabricWorkspaceVO data = new FabricWorkspaceVO();
		FabricWorkspaceVO workspaceRequestVO = workspaceCreateVO.getData();
		log.info("Fabric workspace creation workflow invoked, This is a test log!");
		if(workspaceRequestVO==null || workspaceRequestVO.getName()==null || workspaceRequestVO.getTypeOfProject() ==null ) {
			log.error("Fabric workspace project mandatory fields cannot be null, please check and send valid input");
			MessageDescription invalidMsg = new MessageDescription("Fabric workspace name/type of project cannot be null, please check and send valid input");
			errorMessage.setSuccess(HttpStatus.BAD_REQUEST.name());
			errorMessage.addErrors(invalidMsg);
			responseVO.setData(workspaceRequestVO);
			responseVO.setResponses(errorMessage);
			return new ResponseEntity<>(responseVO, HttpStatus.BAD_REQUEST);
		}else {
				if(workspaceRequestVO.getDescription()==null || workspaceRequestVO.getDivision() == null || workspaceRequestVO.getDataClassification() ==null
				|| workspaceRequestVO.isHasPii() == null || workspaceRequestVO.isTermsOfUse() == null  || workspaceRequestVO.getDepartment() == null || workspaceRequestVO.getSubscription() == null) {
					log.error("Fabric workspace project mandatory fields cannot be null for project, please check and send valid input.");
					MessageDescription invalidMsg = new MessageDescription("Fabric workspace project mandatory fields cannot be null for project, please check and send valid input.");
					errorMessage.setSuccess(HttpStatus.BAD_REQUEST.name());
					errorMessage.addErrors(invalidMsg);
					responseVO.setData(workspaceRequestVO);
					responseVO.setResponses(errorMessage);
					return new ResponseEntity<>(responseVO, HttpStatus.BAD_REQUEST);
				}			
		}
		workspaceRequestVO.setName(workspaceRequestVO.getName().trim());
		if(workspaceRequestVO!=null && workspaceRequestVO.getName()!=null && "Admin monitoring".equalsIgnoreCase(workspaceRequestVO.getName())) {
			log.error("Fabric workspace project name cannot be Admin monitoring, cannot use reserve keyword. Please send valid input");
			MessageDescription invalidMsg = new MessageDescription("Fabric workspace project name cannot be Admin monitoring, cannot use reserve keyword. Please send valid input");
			errorMessage.setSuccess(HttpStatus.BAD_REQUEST.name());
			errorMessage.addErrors(invalidMsg);
			responseVO.setData(workspaceRequestVO);
			responseVO.setResponses(errorMessage);
			return new ResponseEntity<>(responseVO, HttpStatus.BAD_REQUEST);
		}
		if(workspaceRequestVO!=null && workspaceRequestVO.getName()!=null && workspaceRequestVO.getName().trim().isEmpty()) {
			log.error("Fabric workspace project name cannot be empty or only whitespace. Please send valid input");
			MessageDescription invalidMsg = new MessageDescription("Fabric workspace project name cannot be empty or only whitespace. Please send valid input");
			errorMessage.setSuccess(HttpStatus.BAD_REQUEST.name());
			errorMessage.addErrors(invalidMsg);
			responseVO.setData(workspaceRequestVO);
			responseVO.setResponses(errorMessage);
			return new ResponseEntity<>(responseVO, HttpStatus.BAD_REQUEST);
		}
		if(workspaceRequestVO!=null && workspaceRequestVO.getName()!=null && workspaceRequestVO.getName().matches(".*[^a-zA-Z0-9-_ ].*")) {
			log.error("Fabric workspace project name {} may only consist of letters, numbers, hyphens, underscores, or spaces. Please send valid input",workspaceRequestVO.getName());
			MessageDescription invalidMsg = new MessageDescription("Fabric workspace project may only consist of letters, numbers, hyphens, underscores, or spaces. Please send valid input");
			errorMessage.setSuccess(HttpStatus.BAD_REQUEST.name());
			errorMessage.addErrors(invalidMsg);
			responseVO.setData(workspaceRequestVO);
			responseVO.setResponses(errorMessage);
			return new ResponseEntity<>(responseVO, HttpStatus.BAD_REQUEST);
		}

		// if(workspaceRequestVO.getSecondaryRoleApproverId()!=null && !"".equalsIgnoreCase(workspaceRequestVO.getSecondaryRoleApproverId()))
		// {
		// 	CreatedByVO secondaryRoleApproverDetails = identityClient.getUserDetails(workspaceRequestVO.getSecondaryRoleApproverId());
		// 		if(!(secondaryRoleApproverDetails != null && (secondaryRoleApproverDetails.getId()!=null || !"".equalsIgnoreCase(workspaceRequestVO.getSecondaryRoleApproverId())))){
		// 			log.error("couldnt get the secondary role approver details for id: {}.",workspaceRequestVO.getSecondaryRoleApproverId());
		// 			MessageDescription invalidMsg = new MessageDescription("couldnt get the secondary role approver details, please provide valid userId.");
		// 			errorMessage.setSuccess(HttpStatus.BAD_REQUEST.name());
		// 			errorMessage.addErrors(invalidMsg);
		// 			responseVO.setData(workspaceRequestVO);
		// 			responseVO.setResponses(errorMessage);
		// 			return new ResponseEntity<>(responseVO, HttpStatus.BAD_REQUEST);
		// 		}
		// }

		// if(workspaceRequestVO.getCustomEntitlementName()!=null && !"".equalsIgnoreCase(workspaceRequestVO.getCustomEntitlementName()))
		// {
		// 	EntiltlemetDetailsDto entitlementDetails = identityClient.getEntitlement(workspaceRequestVO.getCustomEntitlementName());
		// 		if(!(entitlementDetails!=null && entitlementDetails.getEntitlementId()!=null)){
		// 				log.error("couldnt get custom entitlement details for name: {}.",workspaceRequestVO.getCustomEntitlementName());
		// 				MessageDescription invalidMsg = new MessageDescription("couldnt get the custom entitlement details, please provide valid entitlement name.");
		// 				errorMessage.setSuccess(HttpStatus.BAD_REQUEST.name());
		// 				errorMessage.addErrors(invalidMsg);
		// 				responseVO.setData(workspaceRequestVO);
		// 				responseVO.setResponses(errorMessage);
		// 				return new ResponseEntity<>(responseVO, HttpStatus.BAD_REQUEST);
		// 		}
		// }
		if(workspaceRequestVO.getCustomGroupName()!=null && !"".equalsIgnoreCase(workspaceRequestVO.getCustomGroupName())){
			MicrosoftGroupDetailDto searchResult = fabricWorkspaceClient.searchGroup(workspaceRequestVO.getCustomGroupName());
					if(! (searchResult!=null && searchResult.getId()!=null)) {
						GenericMessage failedResponse = new GenericMessage();
						List<MessageDescription> messages = new ArrayList<>();
						MessageDescription message = new MessageDescription();
						message.setMessage("couldnt get group details for name:"+workspaceRequestVO.getCustomGroupName()+ " Failed to create workspace");
						messages.add(message);
						failedResponse.addErrors(message);
						failedResponse.setSuccess(HttpStatus.BAD_REQUEST.name());
						responseVO.setData(workspaceRequestVO);
						responseVO.setResponses(failedResponse);
						log.error("couldnt get group details for name {}, Failed to create workspace ",workspaceRequestVO.getCustomGroupName());
						return new ResponseEntity<>(responseVO, HttpStatus.BAD_REQUEST);
					}else{
						workspaceRequestVO.setCustomGroupName(searchResult.getDisplayName());
					}			
		}

	if (workspaceRequestVO.getCustomGroupNameCollection() != null 
        && !workspaceRequestVO.getCustomGroupNameCollection().isEmpty()) {

		List<CustomGroupNameCollectionVO> validGroupNames = new ArrayList<>();

		for (CustomGroupNameCollectionVO groupObj : workspaceRequestVO.getCustomGroupNameCollection()
			.stream()
			.filter(Objects::nonNull)
			.filter(g -> g.getGroupName() != null && !g.getGroupName().trim().isEmpty())
			.collect(Collectors.toList())) {

				String inputRole = groupObj.getRoleName();
				String normalizedRole = capitalizeFirstLetter(inputRole.trim().toLowerCase());
				Set<String> validRoles = Set.of("Admin", "Member", "Viewer", "Contributor");
				if (!validRoles.contains(normalizedRole)) {
					GenericMessage failedResponse = new GenericMessage();
					MessageDescription message = new MessageDescription();
					message.setMessage("Invalid role name '" + inputRole + "' for group: " + groupObj.getGroupName() +
							". Allowed values are: " + validRoles);
					failedResponse.addErrors(message);
					failedResponse.setSuccess(HttpStatus.BAD_REQUEST.name());

					responseVO.setData(workspaceRequestVO);
					responseVO.setResponses(failedResponse);
					log.error("Invalid role name '{}' for group '{}'", inputRole, groupObj.getGroupName());
					return new ResponseEntity<>(responseVO, HttpStatus.BAD_REQUEST);
				}
				log.info("Validating group name: {}", groupObj.getGroupName());

				String groupName = groupObj.getGroupName().trim();
				MicrosoftGroupDetailDto searchResult = fabricWorkspaceClient.searchGroup(groupName);
				if (searchResult == null || searchResult.getId() == null) {
					GenericMessage failedResponse = new GenericMessage();
					MessageDescription message = new MessageDescription();
					message.setMessage("Couldn't get group details for name: " + groupName + ". Failed to create workspace.");
					failedResponse.addErrors(message);
					failedResponse.setSuccess(HttpStatus.BAD_REQUEST.name());

					responseVO.setData(workspaceRequestVO);
					responseVO.setResponses(failedResponse);
					log.error("Couldn't get group details for name {}, Failed to create workspace", groupName);
					return new ResponseEntity<>(responseVO, HttpStatus.BAD_REQUEST);
				} else {
					CustomGroupNameCollectionVO validGroup = new CustomGroupNameCollectionVO();
					validGroup.setGroupName(searchResult.getDisplayName());
					validGroup.setRoleName(normalizedRole); 
					validGroupNames.add(validGroup);
        	}
    	}
    	workspaceRequestVO.setCustomGroupNameCollection(validGroupNames);
	}

		CreatedByVO requestUser = this.userStore.getVO();
		List<MessageDescription> errors = new ArrayList<>();

		if(!FabricWorkspaceController.isTechnicalUser(requestUser.getId())){
			workspaceRequestVO.setCreatedBy(requestUser);
			workspaceRequestVO.setInitiatedBy(null);
		}else{

			if(workspaceCreateVO.getAliasOwnerId()!=null && !"".equalsIgnoreCase(workspaceCreateVO.getAliasOwnerId())){
				CreatedByVO aliasOwnerDetails = identityClient.getUserDetails(workspaceCreateVO.getAliasOwnerId());
				if(aliasOwnerDetails != null && (aliasOwnerDetails.getId()!=null || !"".equalsIgnoreCase(workspaceCreateVO.getAliasOwnerId())) ){
					workspaceRequestVO.setCreatedBy(aliasOwnerDetails);
					workspaceRequestVO.setInitiatedBy(requestUser.getId());
				}else{
					GenericMessage failedResponse = new GenericMessage();
					List<MessageDescription> messages = new ArrayList<>();
					MessageDescription message = new MessageDescription();
					message.setMessage("couldnt get alias owner details for id:"+workspaceCreateVO.getAliasOwnerId()+ " Failed to create workspace");
					messages.add(message);
					failedResponse.addErrors(message);
					failedResponse.setSuccess(HttpStatus.BAD_REQUEST.name());
					responseVO.setData(workspaceRequestVO);
					responseVO.setResponses(failedResponse);
					log.error("couldnt get alias user details for id:{}",workspaceCreateVO.getAliasOwnerId());
					return new ResponseEntity<>(responseVO, HttpStatus.BAD_REQUEST);
				}
			}else{
				GenericMessage failedResponse = new GenericMessage();
					List<MessageDescription> messages = new ArrayList<>();
					MessageDescription message = new MessageDescription();
					message.setMessage("Technical user cannot create fabric workspace without alias owner, Bad Request...");
					messages.add(message);
					failedResponse.addErrors(message);
					failedResponse.setSuccess("FAILED");
					responseVO.setData(workspaceRequestVO);
					responseVO.setResponses(failedResponse);
					log.error("Technical user cannot create fabric workspace without alias owner, for workspace name {}",workspaceRequestVO.getName());
					return new ResponseEntity<>(responseVO, HttpStatus.BAD_REQUEST);
			}
		}
		try {
			workspaceRequestVO.setId(null);
			workspaceRequestVO.setCreatedOn(new Date());
			ResponseEntity<FabricWorkspaceResponseVO> responseFromService = service.createWorkspace(workspaceRequestVO);
			return responseFromService;
		}catch(Exception e) {
			GenericMessage failedResponse = new GenericMessage();
			List<MessageDescription> messages = new ArrayList<>();
			MessageDescription message = new MessageDescription();
			message.setMessage("Failed to create workspace due to internal error");
			messages.add(message);
			failedResponse.addErrors(message);
			failedResponse.setSuccess("FAILED");
			responseVO.setData(workspaceRequestVO);
			responseVO.setResponses(failedResponse);
			log.error("Exception occurred:{} while creating fabric workspace project {} ", e.getMessage(), workspaceRequestVO.getName());
			return new ResponseEntity<>(responseVO, HttpStatus.INTERNAL_SERVER_ERROR);
		}
	}

	@Override
    @ApiOperation(value = "Delete workspace for a given Id.", nickname = "delete", notes = "Delete workspace for a given identifier.", response = GenericMessage.class, tags={ "fabric-workspaces", })
    @ApiResponses(value = { 
        @ApiResponse(code = 201, message = "Returns message of success or failure", response = GenericMessage.class),
        @ApiResponse(code = 204, message = "Fetch complete, no content found."),
        @ApiResponse(code = 400, message = "Bad request."),
        @ApiResponse(code = 401, message = "Request does not have sufficient credentials."),
        @ApiResponse(code = 403, message = "Request is not authorized."),
        @ApiResponse(code = 405, message = "Method not allowed"),
        @ApiResponse(code = 500, message = "Internal error") })
    @RequestMapping(value = "/fabric-workspaces/{id}",
        produces = { "application/json" }, 
        consumes = { "application/json" },
        method = RequestMethod.DELETE)
    public ResponseEntity<GenericMessage> delete(@ApiParam(value = "Workspace ID to be deleted",required=true) @PathVariable("id") String id){
		FabricWorkspaceVO existingFabricWorkspace = service.getById(id);
		if(existingFabricWorkspace==null || !id.equalsIgnoreCase(existingFabricWorkspace.getId())) {
			log.warn("No Fabric Workspace found with id {}", id);
			return new ResponseEntity<>(null, HttpStatus.NOT_FOUND);
		}
		CreatedByVO requestUser = this.userStore.getVO();
		String creatorId = existingFabricWorkspace.getCreatedBy().getId();
		String initiatedBy = Optional.ofNullable(existingFabricWorkspace.getInitiatedBy()).orElse("");
		if(!requestUser.getId().equalsIgnoreCase(creatorId) && !requestUser.getId().equalsIgnoreCase(initiatedBy)) {
				log.warn("Fabric workspace {} {} doesnt belong to User {} , Not authorized to use others project",id,existingFabricWorkspace.getName(),requestUser.getId()	);
				return new ResponseEntity<>(null, HttpStatus.FORBIDDEN);
		}else {
			GenericMessage deleteResponse = service.delete(id,false);
			if(deleteResponse!=null) {
				if("SUCCESS".equalsIgnoreCase(deleteResponse.getSuccess())) {
					return new ResponseEntity<>(deleteResponse, HttpStatus.OK);
				}else {
					return new ResponseEntity<>(deleteResponse, HttpStatus.INTERNAL_SERVER_ERROR);
				}
			}else {
				GenericMessage response = new GenericMessage();
				response.setSuccess("FAILED");
				List<MessageDescription> errors = new ArrayList<>();
				MessageDescription errMsg = new MessageDescription("");
				errors.add(errMsg);
				response.setErrors(errors);
				return new ResponseEntity<>(response, HttpStatus.INTERNAL_SERVER_ERROR);
			}
		}
    }
	
	@ApiOperation(value = "Delete lakehouse for a given workspace and lakehouse Id.", nickname = "deleteLakehouse", notes = "Delete lakehouse for a given identifier.", response = GenericMessage.class, tags={ "fabric-workspaces", })
    @ApiResponses(value = { 
        @ApiResponse(code = 201, message = "Returns message of success or failure", response = GenericMessage.class),
        @ApiResponse(code = 204, message = "Fetch complete, no content found."),
        @ApiResponse(code = 400, message = "Bad request."),
        @ApiResponse(code = 401, message = "Request does not have sufficient credentials."),
        @ApiResponse(code = 403, message = "Request is not authorized."),
        @ApiResponse(code = 405, message = "Method not allowed"),
        @ApiResponse(code = 500, message = "Internal error") })
    @RequestMapping(value = "/fabric-workspaces/{id}/lakehouses/{lakehouseId}",
        produces = { "application/json" }, 
        consumes = { "application/json" },
        method = RequestMethod.DELETE)
    public ResponseEntity<GenericMessage> deleteLakehouse(@ApiParam(value = "Workspace ID to be deleted",required=true) @PathVariable("id") String id,
    		@ApiParam(value = "Workspace ID to be deleted",required=true) @PathVariable("lakehouseId") String lakehouseId){
		FabricWorkspaceVO existingFabricWorkspace = service.getById(id);
		if(existingFabricWorkspace==null || !id.equalsIgnoreCase(existingFabricWorkspace.getId())) {
			log.warn("No Fabric Workspace found with id {}", id);
			return new ResponseEntity<>(null, HttpStatus.NOT_FOUND);
		}
		CreatedByVO requestUser = this.userStore.getVO();
		String creatorId = existingFabricWorkspace.getCreatedBy().getId();
		if(!requestUser.getId().equalsIgnoreCase(creatorId)) {
				log.warn("Fabric workspace {} {} doesnt belong to User {} , Not authorized to use others project",id,existingFabricWorkspace.getName(),requestUser.getId()	);
				return new ResponseEntity<>(null, HttpStatus.FORBIDDEN);
		}else {
			GenericMessage deleteResponse = service.deleteLakehouse(id,lakehouseId);
			if(deleteResponse!=null) {
				if("SUCCESS".equalsIgnoreCase(deleteResponse.getSuccess())) {
					return new ResponseEntity<>(deleteResponse, HttpStatus.OK);
				}else {
					return new ResponseEntity<>(deleteResponse, HttpStatus.INTERNAL_SERVER_ERROR);
				}
			}else {
				GenericMessage response = new GenericMessage();
				response.setSuccess("FAILED");
				List<MessageDescription> errors = new ArrayList<>();
				MessageDescription errMsg = new MessageDescription("");
				errors.add(errMsg);
				response.setErrors(errors);
				return new ResponseEntity<>(response, HttpStatus.INTERNAL_SERVER_ERROR);
			}
		}
    }
	
	@ApiOperation(value = "Create lakehouse for a given workspace and lakehouse Id.", nickname = "createLakehouse", notes = "Create lakehouse for a given identifier.", response = GenericMessage.class, tags={ "fabric-workspaces", })
    @ApiResponses(value = { 
        @ApiResponse(code = 201, message = "Returns message of success or failure", response = GenericMessage.class),
        @ApiResponse(code = 204, message = "Fetch complete, no content found."),
        @ApiResponse(code = 400, message = "Bad request."),
        @ApiResponse(code = 401, message = "Request does not have sufficient credentials."),
        @ApiResponse(code = 403, message = "Request is not authorized."),
        @ApiResponse(code = 405, message = "Method not allowed"),
        @ApiResponse(code = 500, message = "Internal error") })
    @RequestMapping(value = "/fabric-workspaces/{id}/lakehouses",
        produces = { "application/json" }, 
        consumes = { "application/json" },
        method = RequestMethod.POST)
    public ResponseEntity<GenericMessage> createLakehouse(@ApiParam(value = "Workspace ID",required=true) @PathVariable("id") String id,
    		@ApiParam(value = "Request Body that contains data required for creating a new workspace lakehouse" ,required=true )  @Valid @RequestBody FabricLakehouseCreateRequestVO createRequestVO){
		FabricWorkspaceVO existingFabricWorkspace = service.getById(id);
		if(existingFabricWorkspace==null || !id.equalsIgnoreCase(existingFabricWorkspace.getId())) {
			log.warn("No Fabric Workspace found with id {}", id);
			return new ResponseEntity<>(null, HttpStatus.NOT_FOUND);
		}
		CreatedByVO requestUser = this.userStore.getVO();
		String creatorId = existingFabricWorkspace.getCreatedBy().getId();
		if(!requestUser.getId().equalsIgnoreCase(creatorId)) {
				log.warn("Fabric workspace {} {} doesnt belong to User {} , Not authorized to use others project",id,existingFabricWorkspace.getName(),requestUser.getId()	);
				return new ResponseEntity<>(null, HttpStatus.FORBIDDEN);
		}else {
			GenericMessage createLakehouseResponse = service.createLakehouse(id,createRequestVO);
			if(createLakehouseResponse!=null) {
				if("SUCCESS".equalsIgnoreCase(createLakehouseResponse.getSuccess())) {
					return new ResponseEntity<>(createLakehouseResponse, HttpStatus.OK);
				}else {
					return new ResponseEntity<>(createLakehouseResponse, HttpStatus.INTERNAL_SERVER_ERROR);
				}
			}else {
				GenericMessage response = new GenericMessage();
				response.setSuccess("FAILED");
				List<MessageDescription> errors = new ArrayList<>();
				MessageDescription errMsg = new MessageDescription("");
				errors.add(errMsg);
				response.setErrors(errors);
				return new ResponseEntity<>(response, HttpStatus.INTERNAL_SERVER_ERROR);
			}
		}
    }
	
	@ApiOperation(value = "Create lakehouse s3 shortcut for a given workspace and lakehouse Id.", nickname = "createS3Shortcut", notes = "Create lakehouse s3 shortcut for a given identifier.", response = GenericMessage.class, tags={ "fabric-workspaces", })
    @ApiResponses(value = { 
        @ApiResponse(code = 201, message = "Returns message of success or failure", response = GenericMessage.class),
        @ApiResponse(code = 204, message = "Fetch complete, no content found."),
        @ApiResponse(code = 400, message = "Bad request."),
        @ApiResponse(code = 401, message = "Request does not have sufficient credentials."),
        @ApiResponse(code = 403, message = "Request is not authorized."),
        @ApiResponse(code = 405, message = "Method not allowed"),
        @ApiResponse(code = 500, message = "Internal error") })
    @RequestMapping(value = "/fabric-workspaces/{id}/lakehouses/{lakehouseId}/shortcuts",
        produces = { "application/json" }, 
        consumes = { "application/json" },
        method = RequestMethod.GET)
    public ResponseEntity<FabricShortcutsCollectionVO> getLakehouseS3Shortcut(@ApiParam(value = "Workspace ID",required=true) @PathVariable("id") String id,
    		@ApiParam(value = "Workspace ID to be deleted",required=true) @PathVariable("lakehouseId") String lakehouseId){
		FabricShortcutsCollectionVO response = service.getLakehouseS3Shortcuts(id,lakehouseId);
		if(response!=null && response.getTotalCount() == 0) {
			return new ResponseEntity<>(response, HttpStatus.NO_CONTENT);
		}
		return new ResponseEntity<>(response, HttpStatus.OK);
    }
	
	@ApiOperation(value = "Create lakehouse s3 shortcut for a given workspace and lakehouse Id.", nickname = "createS3Shortcut", notes = "Create lakehouse s3 shortcut for a given identifier.", response = GenericMessage.class, tags={ "fabric-workspaces", })
    @ApiResponses(value = { 
        @ApiResponse(code = 201, message = "Returns message of success or failure", response = GenericMessage.class),
        @ApiResponse(code = 204, message = "Fetch complete, no content found."),
        @ApiResponse(code = 400, message = "Bad request."),
        @ApiResponse(code = 401, message = "Request does not have sufficient credentials."),
        @ApiResponse(code = 403, message = "Request is not authorized."),
        @ApiResponse(code = 405, message = "Method not allowed"),
        @ApiResponse(code = 500, message = "Internal error") })
    @RequestMapping(value = "/fabric-workspaces/{id}/lakehouses/{lakehouseId}/shortcuts",
        produces = { "application/json" }, 
        consumes = { "application/json" },
        method = RequestMethod.POST)
    public ResponseEntity<GenericMessage> createLakehouseS3Shortcut(@ApiParam(value = "Workspace ID",required=true) @PathVariable("id") String id,
    		@ApiParam(value = "Workspace ID to be deleted",required=true) @PathVariable("lakehouseId") String lakehouseId,
    		@ApiParam(value = "Request Body that contains data required for creating a new workspace lakehouse s3 shortcut" ,required=true )  @Valid @RequestBody ShortcutCreateRequestVO createRequestVO){
		FabricWorkspaceVO existingFabricWorkspace = service.getById(id);
		if(existingFabricWorkspace==null || !id.equalsIgnoreCase(existingFabricWorkspace.getId())) {
			log.warn("No Fabric Workspace found with id {}", id);
			return new ResponseEntity<>(null, HttpStatus.NOT_FOUND);
		}
		CreatedByVO requestUser = this.userStore.getVO();
		String creatorId = existingFabricWorkspace.getCreatedBy().getId();
		if(!requestUser.getId().equalsIgnoreCase(creatorId) && ! utility.hasProjectAdminAccess(requestUser.getId(),id)) {
				log.warn("Fabric workspace {} {} doesnt belong to User or user not admin {} , Not authorized to use others project",id,existingFabricWorkspace.getName(),requestUser.getId()	);
				return new ResponseEntity<>(null, HttpStatus.FORBIDDEN);
		}else {
			String email = requestUser.getEmail();
			GenericMessage createLakehouseS3ShortcutResponse = service.createLakehouseS3Shortcut(id,lakehouseId,createRequestVO,email);
			if(createLakehouseS3ShortcutResponse!=null) {
				if("SUCCESS".equalsIgnoreCase(createLakehouseS3ShortcutResponse.getSuccess())) {
					return new ResponseEntity<>(createLakehouseS3ShortcutResponse, HttpStatus.OK);
				}else {
					return new ResponseEntity<>(createLakehouseS3ShortcutResponse, HttpStatus.INTERNAL_SERVER_ERROR);
				}
			}else {
				GenericMessage response = new GenericMessage();
				response.setSuccess("FAILED");
				List<MessageDescription> errors = new ArrayList<>();
				MessageDescription errMsg = new MessageDescription("");
				errors.add(errMsg);
				response.setErrors(errors);
				return new ResponseEntity<>(response, HttpStatus.INTERNAL_SERVER_ERROR);
			}
		}
    }
	
	@ApiOperation(value = "Create lakehouse s3 shortcut for a given workspace and lakehouse Id.", nickname = "createS3Shortcut", notes = "Create lakehouse s3 shortcut for a given identifier.", response = GenericMessage.class, tags={ "fabric-workspaces", })
    @ApiResponses(value = { 
        @ApiResponse(code = 201, message = "Returns message of success or failure", response = GenericMessage.class),
        @ApiResponse(code = 204, message = "Fetch complete, no content found."),
        @ApiResponse(code = 400, message = "Bad request."),
        @ApiResponse(code = 401, message = "Request does not have sufficient credentials."),
        @ApiResponse(code = 403, message = "Request is not authorized."),
        @ApiResponse(code = 405, message = "Method not allowed"),
        @ApiResponse(code = 500, message = "Internal error") })
    @RequestMapping(value = "/fabric-workspaces/{id}/lakehouses/{lakehouseId}/shortcuts/{shortcutId}",
        produces = { "application/json" }, 
        consumes = { "application/json" },
        method = RequestMethod.DELETE)
    public ResponseEntity<GenericMessage> deleteLakehouseS3Shortcut(@ApiParam(value = "Workspace ID",required=true) @PathVariable("id") String id,
    		@ApiParam(value = "lakehouseid",required=true) @PathVariable("lakehouseId") String lakehouseId,
    		@ApiParam(value = "shortcut id to be deleted",required=true) @PathVariable("shortcutId") String shortcutId){
		FabricWorkspaceVO existingFabricWorkspace = service.getById(id);
		if(existingFabricWorkspace==null || !id.equalsIgnoreCase(existingFabricWorkspace.getId())) {
			log.warn("No Fabric Workspace found with id {}", id);
			return new ResponseEntity<>(null, HttpStatus.NOT_FOUND);
		}
		CreatedByVO requestUser = this.userStore.getVO();
		String creatorId = existingFabricWorkspace.getCreatedBy().getId();
		if(!requestUser.getId().equalsIgnoreCase(creatorId) && ! utility.hasProjectAdminAccess(requestUser.getId(),id)) {
				log.warn("Fabric workspace {} {} doesnt belong to User or user not admin {} , Not authorized to use others project",id,existingFabricWorkspace.getName(),requestUser.getId()	);
				return new ResponseEntity<>(null, HttpStatus.FORBIDDEN);
		}else {
			String path = "";
			boolean isPresent = false;
			FabricShortcutsCollectionVO response = service.getLakehouseS3Shortcuts(id,lakehouseId);
			if(response!=null && response.getRecords()!= null && !response.getRecords().isEmpty()) {
				List<ShortcutVO> records = response.getRecords();
				if(records!=null && !records.isEmpty()){
					for(ShortcutVO record : records) {
						if(record!=null && record.getName()!=null && record.getName().equalsIgnoreCase(shortcutId)) {
							isPresent = true;
							path = record.getPath() != null ? record.getPath() : "/Files";
						}
					}
				}
			}
			if(!isPresent) {
				log.warn("No Shortcut {} found with workspace id {} and lakehouse {}", shortcutId, id, lakehouseId);
				return new ResponseEntity<>(null, HttpStatus.NOT_FOUND);
			}
			GenericMessage createLakehouseS3ShortcutResponse = service.deleteLakehouseS3Shortcut(id,lakehouseId,path+"/"+shortcutId);
			if(createLakehouseS3ShortcutResponse!=null) {
				if("SUCCESS".equalsIgnoreCase(createLakehouseS3ShortcutResponse.getSuccess())) {
					return new ResponseEntity<>(createLakehouseS3ShortcutResponse, HttpStatus.OK);
				}else {
					return new ResponseEntity<>(createLakehouseS3ShortcutResponse, HttpStatus.INTERNAL_SERVER_ERROR);
				}
			}else {
				GenericMessage errResponse = new GenericMessage();
				errResponse.setSuccess("FAILED");
				List<MessageDescription> errors = new ArrayList<>();
				MessageDescription errMsg = new MessageDescription("");
				errors.add(errMsg);
				errResponse.setErrors(errors);
				return new ResponseEntity<>(errResponse, HttpStatus.INTERNAL_SERVER_ERROR);
			}
		}
    }
	

	@Override
	@ApiOperation(value = "List of values for available workspaces", nickname = "getWorkspacesLov", notes = "Get all workspaces. This endpoints will be used to get all valid available fabric workspace records.", response = FabricWorkspacesCollectionVO.class, tags={ "lovs", })
    @ApiResponses(value = { 
        @ApiResponse(code = 201, message = "Returns message of success or failure", response = FabricWorkspacesCollectionVO.class),
        @ApiResponse(code = 204, message = "Fetch complete, no content found."),
        @ApiResponse(code = 400, message = "Bad request."),
        @ApiResponse(code = 401, message = "Request does not have sufficient credentials."),
        @ApiResponse(code = 403, message = "Request is not authorized."),
        @ApiResponse(code = 405, message = "Method not allowed"),
        @ApiResponse(code = 500, message = "Internal error") })
    @RequestMapping(value = "/lov/fabric-workspaces",
        produces = { "application/json" }, 
        consumes = { "application/json" },
        method = RequestMethod.GET)
    public ResponseEntity<FabricWorkspacesCollectionVO> getWorkspacesLov(@ApiParam(value = "page number from which listing of workspaces should start. Offset. Example 2") @Valid @RequestParam(value = "offset", required = false) Integer offset,
    		@ApiParam(value = "page size to limit the number of workspaces, Example 15") @Valid @RequestParam(value = "limit", required = false) Integer limit,
    		@ApiParam(value = "Sort workspaces by a given variable like name, createdOn", allowableValues = "name, createdOn") @Valid @RequestParam(value = "sortBy", required = false) String sortBy,
    		@ApiParam(value = "Sort solutions based on the given order, example asc,desc", allowableValues = "asc, desc") @Valid @RequestParam(value = "sortOrder", required = false) String sortOrder){
		FabricWorkspacesCollectionVO collection = new FabricWorkspacesCollectionVO();
		int defaultLimit = 15;
		if (offset == null || offset < 0)
			offset = 0;
		if (limit == null || limit < 0) {
			limit = defaultLimit;
		}
		collection = service.getAllLov(limit, offset);
		HttpStatus responseCode = collection.getRecords()!=null && !collection.getRecords().isEmpty() ? HttpStatus.OK : HttpStatus.NO_CONTENT;
		return new ResponseEntity<>(collection, responseCode);
	}

	
    @Override
    @ApiOperation(value = "Get all workspaces for the user.", nickname = "getAll", notes = "Get all workspaces. This endpoints will be used to get all valid available fabric workspace records.", response = FabricWorkspacesCollectionVO.class, tags={ "fabric-workspaces", })
    @ApiResponses(value = { 
        @ApiResponse(code = 201, message = "Returns message of success or failure", response = FabricWorkspacesCollectionVO.class),
        @ApiResponse(code = 204, message = "Fetch complete, no content found."),
        @ApiResponse(code = 400, message = "Bad request."),
        @ApiResponse(code = 401, message = "Request does not have sufficient credentials."),
        @ApiResponse(code = 403, message = "Request is not authorized."),
        @ApiResponse(code = 405, message = "Method not allowed"),
        @ApiResponse(code = 500, message = "Internal error") })
    @RequestMapping(value = "/fabric-workspaces",
        produces = { "application/json" }, 
        consumes = { "application/json" },
        method = RequestMethod.GET)
    public ResponseEntity<FabricWorkspacesCollectionVO> getAll(
    		@ApiParam(value = "page number from which listing of workspaces should start. Offset. Example 2") @Valid @RequestParam(value = "offset", required = false) Integer offset,
    		@ApiParam(value = "page size to limit the number of workspaces, Example 15") @Valid @RequestParam(value = "limit", required = false) Integer limit,
    		@ApiParam(value = "Sort workspaces by a given variable like name, createdOn", allowableValues = "name, createdOn") @Valid @RequestParam(value = "sortBy", required = false) String sortBy,
    		@ApiParam(value = "Sort solutions based on the given order, example asc,desc", allowableValues = "asc, desc") @Valid @RequestParam(value = "sortOrder", required = false) String sortOrder){
    	FabricWorkspacesCollectionVO collection = new FabricWorkspacesCollectionVO();
		int defaultLimit = 15;
		String user = "";
		List<String> allEntitlementsList = new ArrayList<>();
		if (offset == null || offset < 0)
			offset = 0;
		if (limit == null || limit < 0) 
			limit = defaultLimit;
		
		
		if(this.userStore.getUserInfo() ==null || this.userStore.getVO() == null || this.userStore.getVO().getId() == null || "".equalsIgnoreCase(this.userStore.getVO().getId().trim())) 
			return new ResponseEntity<>(null, HttpStatus.FORBIDDEN);
			
		CreatedByVO requestUser = this.userStore.getVO();
		UserInfo currentUserInfo = this.userStore.getUserInfo();
		allEntitlementsList =  identityClient.getAllUserEntitlements(currentUserInfo.getId());
		user = requestUser.getId();
		collection = service.getAll(limit, offset, user, allEntitlementsList, FabricWorkspaceController.isTechnicalUser(user));
		HttpStatus responseCode = collection.getRecords()!=null && !collection.getRecords().isEmpty() ? HttpStatus.OK : HttpStatus.NO_CONTENT;
		return new ResponseEntity<>(collection, responseCode);
    }

    @Override
    @ApiOperation(value = "Get workspace for a given Id.", nickname = "getById", notes = "Get workspace for a given identifier. This endpoints will be used to get fabric workspace for the given identifier.", response = FabricWorkspacesCollectionVO.class, tags={ "fabric-workspaces", })
    @ApiResponses(value = { 
        @ApiResponse(code = 200, message = "Returns message of success or failure", response = FabricWorkspacesCollectionVO.class),
        @ApiResponse(code = 204, message = "Fetch complete, no content found."),
        @ApiResponse(code = 400, message = "Bad request."),
        @ApiResponse(code = 401, message = "Request does not have sufficient credentials."),
        @ApiResponse(code = 403, message = "Request is not authorized."),
        @ApiResponse(code = 405, message = "Method not allowed"),
        @ApiResponse(code = 500, message = "Internal error") })
    @RequestMapping(value = "/fabric-workspaces/{id}",
        produces = { "application/json" }, 
        consumes = { "application/json" },
        method = RequestMethod.GET)
    public ResponseEntity<FabricWorkspaceVO> getById(@ApiParam(value = "Fabric Workspace ID to be fetched",required=true) @PathVariable("id") String id){
    	
    	FabricWorkspaceVO existingFabricWorkspace = service.getById(id);
		if(existingFabricWorkspace==null || !id.equalsIgnoreCase(existingFabricWorkspace.getId())) {
			log.warn("No Fabric Workspace found with id {}", id);
			return new ResponseEntity<>(null, HttpStatus.NOT_FOUND);
		}
		CreatedByVO requestUser = this.userStore.getVO();
		UserInfo currentUserInfo = this.userStore.getUserInfo();
		List<String> allEntitlementsList = identityClient.getAllUserEntitlements(currentUserInfo.getId());
		List<String> filteredEntitlements = new ArrayList<>();
		if(allEntitlementsList!=null && !allEntitlementsList.isEmpty()) {
			filteredEntitlements = allEntitlementsList.stream().filter(n-> n.contains( applicationId + "." + subgroupPrefix ) && n.contains(id)).collect(Collectors.toList());
		}
		String creatorId = existingFabricWorkspace.getCreatedBy().getId();
		String initiatedBy = Optional.ofNullable(existingFabricWorkspace.getInitiatedBy()).orElse("");
		boolean isCreator = requestUser.getId().equalsIgnoreCase(creatorId);
		boolean isEntitled = filteredEntitlements != null && !filteredEntitlements.isEmpty();
		boolean isFabricAdmin = currentUserInfo.hasFabricAdminAccess();
		boolean isTechnicalUserInitiator = requestUser.getId() != null
				&& FabricWorkspaceController.isTechnicalUser(requestUser.getId())
				&& requestUser.getId().equalsIgnoreCase(initiatedBy);
		if (!isCreator && !isEntitled && !isFabricAdmin && !isTechnicalUserInitiator) {
				log.warn("Fabric workspace {} {} does not belong to User {} , Not authorized to use others project",id,existingFabricWorkspace.getName(),requestUser.getId()	);
				return new ResponseEntity<>(null, HttpStatus.FORBIDDEN);
		}else {
				String userRole = "";
				if(requestUser.getId().equalsIgnoreCase(creatorId)){
					userRole = ConstantsUtility.PERMISSION_OWNER;
				}else if(isTechnicalUserInitiator && (filteredEntitlements == null || filteredEntitlements.isEmpty())){
					userRole = ConstantsUtility.PERMISSION_ADMIN;
				}else{
					userRole = utility.getUserRole(filteredEntitlements);
				}
				existingFabricWorkspace.setUserRole(userRole);
				return new ResponseEntity<>(existingFabricWorkspace, HttpStatus.OK);
		}
    }

	@Override
	@ApiOperation(value = "Update existing workspace.", nickname = "update", notes = "Updates an existing workspace.", response = FabricWorkspaceResponseVO.class, tags={ "fabric-workspaces", })
    @ApiResponses(value = { 
        @ApiResponse(code = 200, message = "Updated successfully", response = FabricWorkspaceResponseVO.class),
        @ApiResponse(code = 400, message = "Bad Request", response = GenericMessage.class),
        @ApiResponse(code = 401, message = "Request does not have sufficient credentials."),
        @ApiResponse(code = 403, message = "Request is not authorized."),
        @ApiResponse(code = 404, message = "No workspace found to update", response = GenericMessage.class),
        @ApiResponse(code = 405, message = "Method not allowed"),
        @ApiResponse(code = 500, message = "Internal error") })
    @RequestMapping(value = "/fabric-workspaces/{id}",
        produces = { "application/json" }, 
        consumes = { "application/json" },
        method = RequestMethod.PUT)
	public ResponseEntity<FabricWorkspaceResponseVO> update(@ApiParam(value = "Fabric Workspace ID to be updated",required=true) @PathVariable("id") String id,
			@ApiParam(value = "Request Body that contains data required for updating an existing workspace" ,required=true )  @Valid @RequestBody FabricWorkspaceUpdateRequestVO workspaceUpdateRequestVO){
		FabricWorkspaceResponseVO responseVO = new FabricWorkspaceResponseVO();
		GenericMessage responses = new GenericMessage();
		List<MessageDescription> errors = new ArrayList<>();
		List<MessageDescription> warnings = new ArrayList<>();
		FabricWorkspaceVO existingFabricWorkspace = service.getById(id);
		if(existingFabricWorkspace==null || !id.equalsIgnoreCase(existingFabricWorkspace.getId())) {
			log.warn("No Fabric Workspace found with id {}", id);
			errors.add(new MessageDescription("Record not found"));
			responseVO.setData(null);
			responses.setErrors(errors);
			responses.setSuccess("FAILED");
			responseVO.setResponses(responses);
			return new ResponseEntity<>(responseVO, HttpStatus.NOT_FOUND);
		}
		
		CreatedByVO requestUser = this.userStore.getVO();
		String creatorId = existingFabricWorkspace.getCreatedBy().getId();
		String initiatedBy = Optional.ofNullable(existingFabricWorkspace.getInitiatedBy()).orElse("");
		UserInfo currentUserInfo = this.userStore.getUserInfo();
		boolean isFabricAdmin = currentUserInfo.hasFabricAdminAccess();
		boolean isTechnicalUserInitiator = requestUser.getId() != null
				&& FabricWorkspaceController.isTechnicalUser(requestUser.getId())
				&& requestUser.getId().equalsIgnoreCase(initiatedBy);
		if(!requestUser.getId().equalsIgnoreCase(creatorId) && !isFabricAdmin && !isTechnicalUserInitiator) {
				log.warn("Fabric workspace doesnt belong to User, Not authorized to update",id,existingFabricWorkspace.getName());
				errors.add(new MessageDescription("User is not the owner of the workspace. Not authorized to update."));
				responseVO.setData(null);
				responses.setErrors(errors);
				responses.setSuccess("FAILED");
				responseVO.setResponses(responses);
				return new ResponseEntity<>(responseVO, HttpStatus.FORBIDDEN);
		}else {
			if(isTechnicalUserInitiator) {
				log.info("Technical user {} authorized to update workspace {} {} as initiator", requestUser.getId(), id, existingFabricWorkspace.getName());
			}
			if(isTechnicalUserInitiator && (workspaceUpdateRequestVO.getProjectId() == null || workspaceUpdateRequestVO.getProjectId().isBlank())) {
				log.warn("Technical user {} attempted to update workspace {} {} without projectId", requestUser.getId(), id, existingFabricWorkspace.getName());
				errors.add(new MessageDescription("projectId is mandatory when updating a workspace as a technical user."));
				responseVO.setData(null);
				responses.setErrors(errors);
				responses.setSuccess("FAILED");
				responseVO.setResponses(responses);
				return new ResponseEntity<>(responseVO, HttpStatus.BAD_REQUEST);
			}
			
			if(workspaceUpdateRequestVO.getArcherId()!=null)
				existingFabricWorkspace.setArcherId(workspaceUpdateRequestVO.getArcherId());
			if(workspaceUpdateRequestVO.getProcedureId()!=null)
				existingFabricWorkspace.setProcedureId(workspaceUpdateRequestVO.getProcedureId());
			if(workspaceUpdateRequestVO.getCostCenter()!=null)
				existingFabricWorkspace.setCostCenter(workspaceUpdateRequestVO.getCostCenter());
			if(workspaceUpdateRequestVO.getDataClassification()!=null)
				existingFabricWorkspace.setDataClassification(workspaceUpdateRequestVO.getDataClassification());
			if(workspaceUpdateRequestVO.getTypeOfProject()!=null)
				existingFabricWorkspace.setTypeOfProject(workspaceUpdateRequestVO.getTypeOfProject());
			if(workspaceUpdateRequestVO.getDivisionId()!=null)
				existingFabricWorkspace.setDivisionId(workspaceUpdateRequestVO.getDivisionId());
			if(workspaceUpdateRequestVO.getDivision()!=null)
				existingFabricWorkspace.setDivision(workspaceUpdateRequestVO.getDivision());
			if(workspaceUpdateRequestVO.getSubDivisionId()!=null)
				existingFabricWorkspace.setSubDivisionId(workspaceUpdateRequestVO.getSubDivisionId());
			if(workspaceUpdateRequestVO.getSubDivision()!=null)
				existingFabricWorkspace.setSubDivision(workspaceUpdateRequestVO.getSubDivision());
			if(workspaceUpdateRequestVO.getDepartment()!=null)
				existingFabricWorkspace.setDepartment(workspaceUpdateRequestVO.getDepartment());
			if(workspaceUpdateRequestVO.getTags()!=null)
				existingFabricWorkspace.setTags(workspaceUpdateRequestVO.getTags());
			if(workspaceUpdateRequestVO.isTermsOfUse()!=null)
				existingFabricWorkspace.setTermsOfUse(workspaceUpdateRequestVO.isTermsOfUse());
			if(workspaceUpdateRequestVO.isHasPii()!=null)
				existingFabricWorkspace.setHasPii(workspaceUpdateRequestVO.isHasPii());
			if(workspaceUpdateRequestVO.getInternalOrder()!=null)
				existingFabricWorkspace.setInternalOrder(workspaceUpdateRequestVO.getInternalOrder());
			if (workspaceUpdateRequestVO.getAppId() != null)
				existingFabricWorkspace.setAppId(workspaceUpdateRequestVO.getAppId());			
			if (workspaceUpdateRequestVO.getLeanIXDetails() != null)
				existingFabricWorkspace.setLeanIXDetails(workspaceUpdateRequestVO.getLeanIXDetails());
			if(workspaceUpdateRequestVO.getProjectId() != null)
				existingFabricWorkspace.setProjectId(workspaceUpdateRequestVO.getProjectId());
			if(workspaceUpdateRequestVO.getSubscription() !=null)
				existingFabricWorkspace.setSubscription(FabricWorkspaceVO.SubscriptionEnum.valueOf(workspaceUpdateRequestVO.getSubscription().name()));
			
			if(workspaceUpdateRequestVO.getName()!=null)
				existingFabricWorkspace.setName(workspaceUpdateRequestVO.getName());
			if(workspaceUpdateRequestVO.getDescription()!=null)
				existingFabricWorkspace.setDescription(workspaceUpdateRequestVO.getDescription());

			existingFabricWorkspace.setRelatedReports(workspaceUpdateRequestVO.getRelatedReports());
			existingFabricWorkspace.setRelatedSolutions(workspaceUpdateRequestVO.getRelatedSolutions());
			existingFabricWorkspace.setLastModifiedOn(new Date());
			service.populateLeanIXDetailsFromProject(existingFabricWorkspace);
			try {
				FabricWorkspaceVO updatedRecord = service.updateFabricProject(existingFabricWorkspace, errors);
				responseVO.setData(updatedRecord);
				responses.setSuccess("SUCCESS");
				responses.setErrors(errors);
				responses.setWarnings(new ArrayList<>());
				responseVO.setResponses(responses);
				log.info("Fabric workspace {} {}  updated successfully",id,existingFabricWorkspace.getName());
				return new ResponseEntity<>(responseVO, HttpStatus.OK);
			}catch(Exception e) {
				errors.add(new MessageDescription("Failed to update record with exception " + e.getMessage()));
				responseVO.setData(null);
				responses.setErrors(errors);
				responses.setSuccess("FAILED");
				responseVO.setResponses(responses);
				log.error("Failed to update Fabric workspace {} {} with exception {} ",id,existingFabricWorkspace.getName(),e.getMessage());
				return new ResponseEntity<>(responseVO, HttpStatus.INTERNAL_SERVER_ERROR);
			}
		}
	}


	@Override
	@ApiOperation(value = "request a  fabric workspace role for a user.", nickname = "requestRole", notes = "request a  fabric workspace role for a user.", response = GenericMessage.class, tags={ "fabric-workspaces", })
    @ApiResponses(value = { 
        @ApiResponse(code = 201, message = "Returns message of succes or failure ", response = GenericMessage.class),
        @ApiResponse(code = 400, message = "Bad Request", response = GenericMessage.class),
        @ApiResponse(code = 401, message = "Request does not have sufficient credentials."),
        @ApiResponse(code = 403, message = "Request is not authorized."),
        @ApiResponse(code = 405, message = "Method not allowed"),
        @ApiResponse(code = 500, message = "Internal error") })
    @RequestMapping(value = "/fabric-workspaces/{id}/rolerequest",
        produces = { "application/json" }, 
        consumes = { "application/json" },
        method = RequestMethod.POST)
    public ResponseEntity<GenericMessage> requestRole(@ApiParam(value = "",required=true) @PathVariable("id") String id,@ApiParam(value = "Request Body that contains data required for requesting a workspace role" ,required=true )  @Valid @RequestBody FabricWorkspaceRoleRequestVO roleRequestVO){
		GenericMessage response = new GenericMessage();
		List<MessageDescription> errors = new ArrayList<>();
		List<MessageDescription> warnings = new ArrayList<>();
		response.setErrors(errors);
		response.setWarnings(warnings);
		UserInfo userInfo = this.userStore.getUserInfo();
		try{

			if(roleRequestVO.getData().getRoleList()==null || roleRequestVO.getData().getRoleList().isEmpty()){
				errors.add(new MessageDescription("Failed to request roles for the user, Atleast one Role Id should be there. Bad Request "));
				response.setErrors(errors);
				response.setWarnings(warnings);
				response.setSuccess("FAILED");
				log.error("Failed to request roles for the user, Atleast one Role Id should be there. Bad Request");
				return new ResponseEntity<>(response, HttpStatus.BAD_REQUEST);
			}
			if(roleRequestVO.getData().getReason().length()<20){
				errors.add(new MessageDescription("Failed to request roles for the user, Reason should be atleast of 20 characters. Bad Request "));
				response.setErrors(errors);
				response.setWarnings(warnings);
				response.setSuccess("FAILED");
				log.error("Failed to request roles for the user, Reason should be atleast of 20 characters. Bad Request");
				return new ResponseEntity<>(response, HttpStatus.BAD_REQUEST);
			}
			List<RolesVO> roleList = roleRequestVO.getData().getRoleList();
			DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd");
			Set<String> userIds = new HashSet<>();

			if(roleRequestVO.getUserId() != null && !roleRequestVO.getUserId().isEmpty()){
				log.info("user : " +userInfo.getId() + " is trying to raise an access request onbehalf of the different user's to the workspace Id: " + id + " for the users: " + roleRequestVO.getUserId().toString());
				userIds.addAll(roleRequestVO.getUserId());
			} else {
				log.info("user : " + userInfo.getId() + " is trying to raise an access request for the workspace Id: " + id);
				userIds.add(userInfo.getId());
			}

			response.setSuccess("SUCCESS");
			for(RolesVO role : roleList){

				LocalDate validFrom = LocalDate.parse(role.getValidFrom(), formatter);
            	LocalDate validTo = LocalDate.parse(role.getValidTo(), formatter);
				if(validTo.isBefore(validFrom)){
					errors.add(new MessageDescription("Failed to request roles for the user, validTo date must be after validFrom date. Bad Request "));
					response.setErrors(errors);
					response.setWarnings(warnings);
					response.setSuccess("FAILED");
					log.error("Failed to request roles for the user,  validTo date must be after validFrom date. Bad Request");
					return new ResponseEntity<>(response, HttpStatus.BAD_REQUEST);
				}
				for(String userId : userIds){
					GenericMessage currentResponse = service.requestRoles(roleRequestVO, userId);

					response.getErrors().addAll(currentResponse.getErrors());
					response.getWarnings().addAll(currentResponse.getWarnings());
					if(currentResponse != null && !"SUCCESS".equalsIgnoreCase(currentResponse.getSuccess())){
						response.setSuccess(currentResponse.getSuccess());
					}
				}
			}

			if (response != null && "SUCCESS".equalsIgnoreCase(response.getSuccess())) {
				log.info("Successfully requested roles for user {}, Fabric workspace {} ", userInfo.getId(), id);
				return new ResponseEntity<>(response, HttpStatus.OK);
			} else {
				log.error("Failed to request roles for user {}, Fabric workspace {}. Response: {}", userInfo.getId(), id, response);
				errors.add(new MessageDescription("Failed to request role. Please contact the role owner or request this role directly in Alice."));
				response.setErrors(errors);
				response.setSuccess("FAILED");
				return new ResponseEntity<>(response, HttpStatus.BAD_REQUEST);
			}
		}catch(Exception e){
			errors.add(new MessageDescription("Failed to request roles for the user  with exception " + e.getMessage()));
				response.setErrors(errors);
				response.setWarnings(warnings);
				response.setSuccess("FAILED");
				log.error("Failed to request role  for user {}, Fabric workspace {} with exception {} ",id,userInfo.getId(),e.getMessage());
				return new ResponseEntity<>(response, HttpStatus.INTERNAL_SERVER_ERROR);
		}
	}

	@Override
	@ApiOperation(value = "create new role from dna application.", nickname = "createRole", notes = "create new role from dna application.", response = GenericMessage.class, tags={ "fabric-workspaces", })
    @ApiResponses(value = { 
        @ApiResponse(code = 201, message = "Returns message of succes or failure ", response = GenericMessage.class),
        @ApiResponse(code = 400, message = "Bad Request", response = GenericMessage.class),
        @ApiResponse(code = 401, message = "Request does not have sufficient credentials."),
        @ApiResponse(code = 403, message = "Request is not authorized."),
        @ApiResponse(code = 405, message = "Method not allowed"),
        @ApiResponse(code = 500, message = "Internal error") })
    @RequestMapping(value = "/fabric-workspaces/createrole",
        produces = { "application/json" }, 
        consumes = { "application/json" },
        method = RequestMethod.POST)
    public ResponseEntity<GenericMessage> createRole(@ApiParam(value = "Request Body that contains data required for requesting a workspace role" ,required=true )  @Valid @RequestBody CreateRoleRequestVO roleRequestVO){
		GenericMessage response = new GenericMessage();
		List<MessageDescription> errors = new ArrayList<>();
		List<MessageDescription> warnings = new ArrayList<>();
		UserInfo userInfo = this.userStore.getUserInfo();
		if (userInfo == null) {
			return aliceRoleCreationForbidden(null);
		}
		CreatedByVO requestUser = this.userStore.getVO();
		if (requestUser == null || requestUser.getId() == null
				|| !service.canCreateAliceRole(requestUser.getId(), userInfo.hasCodespaceAdminAccess())) {
			return aliceRoleCreationForbidden(requestUser == null ? null : requestUser.getId());
		}
		if (roleRequestVO.getData() == null
				|| !Boolean.TRUE.equals(roleRequestVO.getData().isAgreementAccepted())
				|| resolvedAgreementUrl() == null) {
			return aliceRoleAgreementRequired();
		}
		try{

			response = service.createGenericRole(roleRequestVO,requestUser);
			if("SUCCESS".equalsIgnoreCase(response.getSuccess())){
				log.info("Sucessfully created role for  user {}",requestUser.getId());
				return new ResponseEntity<>(response, HttpStatus.OK);
			}else if("CONFLICT".equalsIgnoreCase(response.getSuccess())){
				log.info(" Role Already Exists.");
				return new ResponseEntity<>(response, HttpStatus.CONFLICT);
			}else if("BAD_REQUEST".equalsIgnoreCase(response.getSuccess())){
				return new ResponseEntity<>(response, HttpStatus.BAD_REQUEST);
			}else{
				errors.add(new MessageDescription("Failed to create roles with error"));
				return new ResponseEntity<>(response, HttpStatus.INTERNAL_SERVER_ERROR);
			}

		}catch(Exception e){
			errors.add(new MessageDescription("Failed to create role, please try again."));
			response.setErrors(errors);
			response.setWarnings(warnings);
			response.setSuccess("FAILED");
			log.error("Failed to create role", e);
			return new ResponseEntity<>(response, HttpStatus.INTERNAL_SERVER_ERROR);
		}
	}

	@Override
	@ApiOperation(value = "Check whether the current user can create Alice roles.", nickname = "getAliceRoleCreationEligibility", notes = "Returns whether the current user is authorized to create Alice roles.", response = AliceRoleEligibilityVO.class, tags={ "fabric-workspaces", })
    @ApiResponses(value = {
        @ApiResponse(code = 200, message = "Returns the Alice role creation eligibility.", response = AliceRoleEligibilityVO.class),
        @ApiResponse(code = 401, message = "Request does not have sufficient credentials."),
        @ApiResponse(code = 403, message = "Request is not authorized."),
        @ApiResponse(code = 500, message = "Internal error") })
    @RequestMapping(value = "/fabric-workspaces/createrole/eligibility",
        produces = { "application/json" },
        method = RequestMethod.GET)
	public ResponseEntity<AliceRoleEligibilityVO> getAliceRoleCreationEligibility() {
		UserInfo userInfo = this.userStore.getUserInfo();
		if (userInfo == null) {
			return new ResponseEntity<>(null, HttpStatus.FORBIDDEN);
		}

		CreatedByVO requestUser = this.userStore.getVO();
		if (requestUser == null || requestUser.getId() == null || requestUser.getId().trim().isEmpty()) {
			return new ResponseEntity<>(null, HttpStatus.FORBIDDEN);
		}

		AliceRoleEligibilityVO eligibility = new AliceRoleEligibilityVO();
		eligibility.setCanCreateRole(
				service.canCreateAliceRole(requestUser.getId(), userInfo.hasCodespaceAdminAccess()));
		eligibility.setAgreementUrl(resolvedAgreementUrl());
		return new ResponseEntity<>(eligibility, HttpStatus.OK);
	}

	private String resolvedAgreementUrl() {
		if (aliceRoleAgreementUrl == null) {
			return null;
		}
		String trimmedUrl = aliceRoleAgreementUrl.trim();
		return trimmedUrl.regionMatches(true, 0, "https://", 0, "https://".length())
				? trimmedUrl
				: null;
	}

	private ResponseEntity<GenericMessage> aliceRoleAgreementRequired() {
		GenericMessage response = new GenericMessage();
		response.setSuccess("FAILED");
		response.setErrors(List.of(new MessageDescription(
				"You must accept the Alice role creation agreement before creating a role.")));
		return new ResponseEntity<>(response, HttpStatus.BAD_REQUEST);
	}

	private ResponseEntity<GenericMessage> aliceRoleCreationForbidden(String userId) {
		log.warn("User {} is not authorized to create Alice roles", userId);
		GenericMessage response = new GenericMessage();
		response.setSuccess("FAILED");
		response.setErrors(List.of(new MessageDescription(
				"Only Fabric workspace owners, Fabric workspace admins, Codespaces project owners or admins and Codespaces admins can create Alice roles.")));
		return new ResponseEntity<>(response, HttpStatus.FORBIDDEN);
	}

    @Override
	@ApiOperation(value = "Transfer ownership of a workspace", nickname = "transferWorkspaceOwnership", notes = "Changes the owner of the given workspace to another user.", response = GenericMessage.class, tags={ "fabric-workspaces", })
    @ApiResponses(value = { 
        @ApiResponse(code = 200, message = "Ownership transferred successfully", response = GenericMessage.class),
        @ApiResponse(code = 400, message = "Bad Request"),
        @ApiResponse(code = 401, message = "Request does not have sufficient credentials."),
        @ApiResponse(code = 403, message = "Request is not authorized."),
        @ApiResponse(code = 405, message = "Method not allowed"),
        @ApiResponse(code = 500, message = "Internal error") })
    @RequestMapping(value = "/fabric-workspaces/{id}/transferOwnership",
        produces = { "application/json" }, 
        consumes = { "application/json" },
        method = RequestMethod.PATCH)
    public ResponseEntity<GenericMessage> transferWorkspaceOwnership(@ApiParam(value = "The ID of the workspace",required=true) @PathVariable("id") String id,@ApiParam(value = "The user info of the new owner" ,required=true )  @Valid @RequestBody CreatedByVO userInfo) {

		GenericMessage responses = new GenericMessage();
		List<MessageDescription> errors = new ArrayList<>();
		List<MessageDescription> warnings = new ArrayList<>();
		FabricWorkspaceVO workspaceVo = service.getById(id);
		if(workspaceVo==null || !id.equalsIgnoreCase(workspaceVo.getId())) {
			log.warn("No Fabric Workspace found with id {}", id);
			errors.add(new MessageDescription("Record not found"));
			responses.setErrors(errors);
			responses.setSuccess("FAILED");
			return new ResponseEntity<>(responses, HttpStatus.NOT_FOUND);
		}
		
		CreatedByVO requestUser = this.userStore.getVO();
		String creatorId = workspaceVo.getCreatedBy().getId();
		if(!requestUser.getId().equalsIgnoreCase(creatorId)) {
				log.warn("Fabric workspace doesnt belong to User, Not authorized to transfer ownership",id,workspaceVo.getName());
				errors.add(new MessageDescription("User is not the owner of the workspace. Not authorized to transfer ownership."));
				responses.setErrors(errors);
				responses.setSuccess("FAILED");
				return new ResponseEntity<>(responses, HttpStatus.FORBIDDEN);
		}
		if(creatorId == userInfo.getId()){
			log.warn("Selected user is already the owner of the workspace.",id,workspaceVo.getName());
			errors.add(new MessageDescription("Selected user is already the owner of the workspace."));
			responses.setErrors(errors);
			responses.setSuccess("FAILED");
			return new ResponseEntity<>(responses, HttpStatus.FORBIDDEN);
		}

		GenericMessage responseMessage = service.transferOwnership(workspaceVo, requestUser, userInfo);
		return new ResponseEntity<>(responseMessage, HttpStatus.OK);
	}

	@Override
	@ApiOperation(value = "Take ownership of a workspace", nickname = "takeWorkspaceOwnership", notes = "Allows an Admin to take ownership of a workspace. The current owner will lose ownership and all related privileges.", response = GenericMessage.class, tags = {
			"fabric-workspaces", })
	@ApiResponses(value = {
			@ApiResponse(code = 200, message = "Ownership taken successfully", response = GenericMessage.class),
			@ApiResponse(code = 400, message = "Bad Request"),
			@ApiResponse(code = 401, message = "Request does not have sufficient credentials."),
			@ApiResponse(code = 403, message = "Request is not authorized."),
			@ApiResponse(code = 405, message = "Method not allowed"),
			@ApiResponse(code = 500, message = "Internal error") })
	@RequestMapping(value = "/fabric-workspaces/{id}/takeOwnership", produces = { "application/json" }, consumes = {
			"application/json" }, method = RequestMethod.PATCH)
	public ResponseEntity<GenericMessage> takeWorkspaceOwnership(
			@ApiParam(value = "The ID of the workspace", required = true) @PathVariable("id") String id) {
		GenericMessage responses = new GenericMessage();
		List<MessageDescription> errors = new ArrayList<>();

		FabricWorkspaceVO workspaceVo = service.getById(id);
		if (workspaceVo == null || !id.equalsIgnoreCase(workspaceVo.getId())) {
			log.warn("No Fabric Workspace found with id {}", id);
			errors.add(new MessageDescription("Record not found"));
			responses.setErrors(errors);
			responses.setSuccess("FAILED");
			return new ResponseEntity<>(responses, HttpStatus.NOT_FOUND);
		}

		UserInfo userInfo = this.userStore.getUserInfo();

    	boolean isAdmin = utility.hasProjectAdminAccess(userInfo.getId(), id);

		if (!isAdmin) {
			log.warn("User {} is not authorized to take ownership of workspace {}",
					userInfo.getId(), workspaceVo.getName());
			errors.add(new MessageDescription("Only Admin users are allowed to take ownership of workspaces."));
			responses.setErrors(errors);
			responses.setSuccess("FAILED");
			return new ResponseEntity<>(responses, HttpStatus.FORBIDDEN);
		}

		CreatedByVO currentOwner = workspaceVo.getCreatedBy();

		CreatedByVO adminAsNewOwner = new CreatedByVO();
		adminAsNewOwner.setId(userInfo.getId());
		adminAsNewOwner.setFirstName(userInfo.getFirstName());
		adminAsNewOwner.setLastName(userInfo.getLastName());
		adminAsNewOwner.setEmail(userInfo.getEmail());

		GenericMessage responseMessage = service.transferOwnership(workspaceVo, currentOwner, adminAsNewOwner);
		return new ResponseEntity<>(responseMessage, HttpStatus.OK);
	}

	@Override
	@ApiOperation(value = "get all dna roles for a user.", nickname = "getAllUserDnaRoles", notes = "get all dna roles for a user", response = DnaRoleCollectionVO.class, tags={ "fabric-workspaces", })
    @ApiResponses(value = { 
        @ApiResponse(code = 201, message = "Returns message of succes or failure ", response = DnaRoleCollectionVO.class),
        @ApiResponse(code = 400, message = "Bad Request"),
        @ApiResponse(code = 401, message = "Request does not have sufficient credentials."),
        @ApiResponse(code = 403, message = "Request is not authorized."),
        @ApiResponse(code = 405, message = "Method not allowed"),
        @ApiResponse(code = 500, message = "Internal error") })
    @RequestMapping(value = "/fabric-workspaces/{id}/dnaroles",
        produces = { "application/json" }, 
        consumes = { "application/json" },
        method = RequestMethod.GET)
    public ResponseEntity<DnaRoleCollectionVO> getAllUserDnaRoles(@ApiParam(value = "",required=true) @PathVariable("id") String id){
		UserInfo userInfo = this.userStore.getUserInfo();
		String authToken = userInfo.getAuthToken();
		DnaRoleCollectionVO roleCollection = new DnaRoleCollectionVO();
		try{

			roleCollection = service.getAllUserDnaRoles(userInfo.getId());

			if(roleCollection.getRoles().isEmpty()){
				return new ResponseEntity<>(roleCollection, HttpStatus.NO_CONTENT);
			}else{
				return new ResponseEntity<>(roleCollection, HttpStatus.OK);
			}

		}catch(Exception e){
				log.error("Failed to request role  for user {}, Fabric workspace {} with exception {} ",id,userInfo.getId(),e.getMessage());
				return new ResponseEntity<>(roleCollection, HttpStatus.INTERNAL_SERVER_ERROR);
		}
		
	}

	

	@Override
	@ApiOperation(value = "get the role details.", nickname = "getRoleDetails", notes = "get the role details.", response = AuthoriserRoleDetailsResponseVO.class, tags={ "fabric-workspaces", })
    @ApiResponses(value = { 
        @ApiResponse(code = 201, message = "Returns message of succes or failure ", response = AuthoriserRoleDetailsResponseVO.class),
        @ApiResponse(code = 400, message = "Bad Request"),
        @ApiResponse(code = 401, message = "Request does not have sufficient credentials."),
        @ApiResponse(code = 403, message = "Request is not authorized."),
        @ApiResponse(code = 405, message = "Method not allowed"),
        @ApiResponse(code = 500, message = "Internal error") })
    @RequestMapping(value = "/fabric-workspaces/{roleId}/details",
        produces = { "application/json" }, 
        consumes = { "application/json" },
        method = RequestMethod.GET)
    public ResponseEntity<AuthoriserRoleDetailsResponseVO> getRoleDetails(@ApiParam(value = "",required=true) @PathVariable("roleId") String roleId){
		AuthoriserRoleDetailsResponseVO response = new 	AuthoriserRoleDetailsResponseVO();
		AuthoriserRoleDetailsVO roleDetailsVO = new AuthoriserRoleDetailsVO();
		UserInfo userInfo = this.userStore.getUserInfo();
		CreatedByVO requestUser = userInfo == null ? null : this.userStore.getVO();
		String userId = requestUser == null ? null : requestUser.getId();
		if (!canViewAliceRole(roleId, userInfo, requestUser)) {
			log.warn("User {} is not authorized to view Alice role {}", userId, roleId);
			return new ResponseEntity<>(response, HttpStatus.FORBIDDEN);
		}

		try{

			roleDetailsVO = service.getRoleDetails(roleId);

			if(roleDetailsVO != null){
				response.setData(roleDetailsVO);
				return new ResponseEntity<>(response, HttpStatus.OK);
			}else{
				return new ResponseEntity<>(response, HttpStatus.NO_CONTENT);
			}

		}catch(Exception e){
				log.error("Failed to get role  details for roleId {} with exception {} ",roleId,e.getMessage());
				return new ResponseEntity<>(response, HttpStatus.INTERNAL_SERVER_ERROR);
		}
	}

	@Override
    @ApiOperation(value = "get the EntraID group member details.", nickname = "getGroupMemberDetails", notes = "get the group member details.", response = EntraGroupResponseVO.class, tags={ "fabric-workspaces", })
    @ApiResponses(value = { 
        @ApiResponse(code = 200, message = "Returns message of succes or failure ", response = EntraGroupResponseVO.class),
        @ApiResponse(code = 400, message = "Bad Request"),
        @ApiResponse(code = 401, message = "Request does not have sufficient credentials."),
        @ApiResponse(code = 403, message = "Request is not authorized."),
        @ApiResponse(code = 405, message = "Method not allowed"),
        @ApiResponse(code = 500, message = "Internal error") })
    @RequestMapping(value = "/fabric-workspaces/{roleName}/entraGroupMembers",
        produces = { "application/json" }, 
        consumes = { "application/json" },
        method = RequestMethod.GET)
     public ResponseEntity<EntraGroupResponseVO> getGroupMemberDetails(@ApiParam(value = "",required=true) @PathVariable("roleName") String roleName){
		UserInfo userInfo = this.userStore.getUserInfo();
		CreatedByVO requestUser = userInfo == null ? null : this.userStore.getVO();
		String userId = requestUser == null ? null : requestUser.getId();
		if (!canViewAliceRole(roleName, userInfo, requestUser)) {
			log.warn("User {} is not authorized to view Alice role {}", userId, roleName);
			return new ResponseEntity<>(null, HttpStatus.FORBIDDEN);
		}

		try {
			EntraGroupResponseVO groupResponse = service.getEntraGroupMembers(roleName);

			if (groupResponse == null) {
				return new ResponseEntity<>(HttpStatus.NO_CONTENT);
			}
			return new ResponseEntity<>(groupResponse, HttpStatus.OK);

		} catch (Exception e) {
			log.error("Failed to retrieve Entra ID group details for roleId {} with exception: {}", roleName,
					e.getMessage());
			return new ResponseEntity<>(HttpStatus.INTERNAL_SERVER_ERROR);
		}
	}

	@Override
	public ResponseEntity<List<AzurePrincipalVO>> searchKeyVaultPrincipals(String search, String type) {
		if (search == null || search.isBlank() || search.trim().length() < 3) {
			return new ResponseEntity<>(new ArrayList<>(), HttpStatus.OK);
		}
		try {
			List<AzurePrincipalVO> result = keyVaultService.searchPrincipals(search.trim(), type).stream()
					.map(principal -> {
						AzurePrincipalVO vo = new AzurePrincipalVO();
						vo.setId(principal.getId());
						vo.setDisplayName(principal.getDisplayName());
						vo.setMail(principal.getMail());
						vo.setAppId(principal.getAppId());
						vo.setServicePrincipalType(principal.getServicePrincipalType());
						vo.setPrincipalType(principal.getPrincipalType());
						vo.setKind(principal.getKind());
						vo.setIdentifier(principal.getIdentifier());
						return vo;
					}).collect(Collectors.toList());
			return new ResponseEntity<>(result, HttpStatus.OK);
		} catch (Exception e) {
			log.error("Failed to search Entra ID principals of type {} with exception: {}", type, e.getMessage(), e);
			return new ResponseEntity<>(new ArrayList<>(), HttpStatus.INTERNAL_SERVER_ERROR);
		}
	}

	private boolean canViewAliceRole(String roleId, UserInfo userInfo, CreatedByVO requestUser) {
		if (userInfo == null || requestUser == null || requestUser.getId() == null) {
			return false;
		}

		return userInfo.hasSuperAdminAccess() || userInfo.hasFabricAdminAccess()
				|| service.isRoleOwner(roleId, requestUser.getId());
	}

	public static boolean isTechnicalUser(String id) {
        if (id.length() == 7 && id.startsWith("TE")) {
            String numericPart = id.substring(2);
            if (numericPart.matches("\\d{5}")) {
                return true;
            }
        }
        return false;
	}


	@Override
	 @ApiOperation(value = "Get tables for a given lakehouse", nickname = "getLakehouseTables", notes = "Get all tables for a given Fabric lakehouse under a workspace.", response = LakehouseTableCollectionResponseVO.class, tags={ "fabric-workspaces", })
    @ApiResponses(value = { 
        @ApiResponse(code = 200, message = "List of tables in the lakehouse", response = LakehouseTableCollectionResponseVO.class),
        @ApiResponse(code = 204, message = "Fetch complete, but no tables found."),
        @ApiResponse(code = 400, message = "Bad request."),
        @ApiResponse(code = 401, message = "Request does not have valid credentials."),
        @ApiResponse(code = 403, message = "Request is not authorized."),
        @ApiResponse(code = 405, message = "Method not allowed."),
        @ApiResponse(code = 500, message = "Internal server error.") })
    @RequestMapping(value = "/fabric-workspaces/lakehouses/tables",
        produces = { "application/json" }, 
        consumes = { "application/json" },
        method = RequestMethod.GET)
    public ResponseEntity<LakehouseTableCollectionResponseVO> getLakehouseTables(@NotNull @ApiParam(value = "", required = true) @Valid @RequestParam(value = "workspaceId", required = true) String workspaceId,@NotNull @ApiParam(value = "", required = true) @Valid @RequestParam(value = "lakehouseId", required = true) String lakehouseId){
		try{
			LakehouseTableCollectionResponseVO response = fabricCDCPushServiceClient.getLakehouseTables(workspaceId, lakehouseId);
			if (response != null && response.getData()!=null && response.getResponseCode().equalsIgnoreCase(HttpStatus.OK.toString())) {
				return new ResponseEntity<>(response, HttpStatus.OK);
			} else {
				return new ResponseEntity<>(response, response.getResponseCode() != null ? HttpStatus.valueOf(response.getResponseCode()) : HttpStatus.NO_CONTENT);
			}
		} catch (Exception e) {
			log.error("Failed to retrieve lakehouse tables for workspaceId {} and lakehouseId {} with exception: {}", workspaceId, lakehouseId, e.getMessage());
			return new ResponseEntity<>(HttpStatus.INTERNAL_SERVER_ERROR);
		}
	}


	@Override
	 @ApiOperation(value = "Get table schema", nickname = "getTableSchema", notes = "Get column schema for a table inside a Fabric lakehouse.", response = LakehouseColumnCollectionResponseVO.class, tags={ "fabric-workspaces", })
    @ApiResponses(value = { 
        @ApiResponse(code = 200, message = "Successfully fetched table schema.", response = LakehouseColumnCollectionResponseVO.class),
        @ApiResponse(code = 204, message = "Fetch complete, but no schema found."),
        @ApiResponse(code = 400, message = "Bad request."),
        @ApiResponse(code = 401, message = "Request does not have valid credentials."),
        @ApiResponse(code = 403, message = "Request is not authorized."),
        @ApiResponse(code = 405, message = "Method not allowed."),
        @ApiResponse(code = 500, message = "Internal server error.") })
    @RequestMapping(value = "/fabric-workspaces/lakehouses/table/schema",
        produces = { "application/json" }, 
        consumes = { "application/json" },
        method = RequestMethod.GET)
    public ResponseEntity<LakehouseColumnCollectionResponseVO> getTableSchema(@NotNull @ApiParam(value = "", required = true) @Valid @RequestParam(value = "workspaceId", required = true) String workspaceId,@NotNull @ApiParam(value = "", required = true) @Valid @RequestParam(value = "lakehouseId", required = true) String lakehouseId,@NotNull @ApiParam(value = "", required = true) @Valid @RequestParam(value = "tableName", required = true) String tableName,@ApiParam(value = "") @Valid @RequestParam(value = "schemaName", required = false) String schemaName){
		try{
			LakehouseColumnCollectionResponseVO response = fabricCDCPushServiceClient.getTableSchema(workspaceId, lakehouseId, schemaName, tableName);
			if (response != null && response.getData()!=null && response.getResponseCode().equalsIgnoreCase(HttpStatus.OK.toString())) {
				return new ResponseEntity<>(response, HttpStatus.OK);
			} else {
				return new ResponseEntity<>(response, response.getResponseCode() != null ? HttpStatus.valueOf(response.getResponseCode()) : HttpStatus.NO_CONTENT);
			}
		} catch (Exception e) {
			log.error("Failed to retrieve table schema for workspaceId {} and lakehouseId {} with exception: {}", workspaceId, lakehouseId, e.getMessage());
			return new ResponseEntity<>(HttpStatus.INTERNAL_SERVER_ERROR);
		}
    }
	private String capitalizeFirstLetter(String str) {
		if (str == null || str.isEmpty()) {
			return str;
		}
		return str.substring(0, 1).toUpperCase() + str.substring(1).toLowerCase();
	}

		    
	@Override
    @ApiOperation(value = "Search ADA Projects", nickname = "searchADAProjects", notes = "Search ADA Projects by project name,", response = ADAProjectDetailsCollectionVO.class, tags={ "fabric-workspaces", })
    @ApiResponses(value = { 
        @ApiResponse(code = 200, message = "List of ADA Projects matching search criteria", response = ADAProjectDetailsCollectionVO.class),
        @ApiResponse(code = 204, message = "No ADA Projects found matching search criteria"),
        @ApiResponse(code = 400, message = "Bad request"),
        @ApiResponse(code = 500, message = "Internal server error") })
    @RequestMapping(value = "/fabric-workspaces/searchADAProjects",
        produces = { "application/json" }, 
        consumes = { "application/json" },
        method = RequestMethod.GET)
    public ResponseEntity<ADAProjectDetailsCollectionVO> searchADAProjects(
        @ApiParam(value = "Filter by project name (optional)") @Valid @RequestParam(value = "projectName", required = false) String projectName) {
           
			log.info("Received request to search ADA Projects. projectName='{}'", projectName);
            ADAProjectDetailsCollectionVO collection = service.searchProjects(projectName);
            if (collection.getRecords() == null || collection.getRecords().isEmpty()) {
				log.info("No ADA Projects found for search term '{}'", projectName);
                return new ResponseEntity<>(collection, HttpStatus.NO_CONTENT);
            }
			log.info("Found {} ADA Projects for search term '{}'", collection.getRecords().size(), projectName);
            return new ResponseEntity<>(collection, HttpStatus.OK);
    }

	@Override
	@ApiOperation(value = "Create Azure Key Vault with data governance", nickname = "createKeyVault", 
		notes = "Creates an Azure Key Vault with data governance fields and role assignment for the creator.", 
		response = KeyVaultResponseVO.class, tags={ "fabric-workspaces", })
	@ApiResponses(value = { 
		@ApiResponse(code = 201, message = "Returns Key Vault data with success or failure messages", response = KeyVaultResponseVO.class),
		@ApiResponse(code = 400, message = "Bad request - validation failed."),
		@ApiResponse(code = 401, message = "Request does not have sufficient credentials."),
		@ApiResponse(code = 403, message = "Request is not authorized."),
		@ApiResponse(code = 409, message = "Key Vault name already exists."),
		@ApiResponse(code = 500, message = "Internal error") })
	@RequestMapping(value = "/fabric-workspaces/keyVault",
		produces = { "application/json" }, 
		consumes = { "application/json" },
		method = RequestMethod.POST)
	public ResponseEntity<KeyVaultResponseVO> createKeyVault(
			@ApiParam(value = "Request body for Key Vault creation with data governance fields", required=true) 
			@Valid @RequestBody KeyVaultCreateRequestVO createRequestVO) {
		KeyVaultResponseVO responseVO = new KeyVaultResponseVO();
		GenericMessage errorMessage = new GenericMessage();
		KeyVaultVO vo = createRequestVO.getData();
		
		if (vo == null || vo.getKeyVaultName() == null) {
			log.error("Key Vault mandatory fields cannot be null, please check and send valid input");
			MessageDescription invalidMsg = new MessageDescription("Key Vault name cannot be null, please check and send valid input");
			errorMessage.setSuccess(HttpStatus.BAD_REQUEST.name());
			errorMessage.addErrors(invalidMsg);
			responseVO.setData(vo);
			responseVO.setResponses(errorMessage);
			return new ResponseEntity<>(responseVO, HttpStatus.BAD_REQUEST);
		} else {
			if (vo.getDivision() == null || vo.getDataClassification() == null
					|| vo.isHasPii() == null || vo.getDepartment() == null) {
				log.error("Key Vault mandatory fields cannot be null, please check and send valid input.");
				MessageDescription invalidMsg = new MessageDescription("Key Vault mandatory fields (division, dataClassification, hasPii, department) cannot be null, please check and send valid input.");
				errorMessage.setSuccess(HttpStatus.BAD_REQUEST.name());
				errorMessage.addErrors(invalidMsg);
				responseVO.setData(vo);
				responseVO.setResponses(errorMessage);
				return new ResponseEntity<>(responseVO, HttpStatus.BAD_REQUEST);
			}
		}
		
		try {
			log.info("Received request to create Key Vault: {}", vo.getKeyVaultName());
			return keyVaultService.createKeyVault(vo);
			
		} catch (Exception e) {
			log.error("Failed to create Key Vault {} with exception: {}", vo.getKeyVaultName(), e.getMessage(), e);
			errorMessage.setSuccess("FAILED");
			List<MessageDescription> errors = new ArrayList<>();
			MessageDescription error = new MessageDescription(
					"Failed to create the Key Vault due to an unexpected error. Please try again later.");
			errors.add(error);
			errorMessage.setErrors(errors);
			errorMessage.setWarnings(new ArrayList<>());
			responseVO.setData(null);
			responseVO.setResponses(errorMessage);
			return new ResponseEntity<>(responseVO, HttpStatus.INTERNAL_SERVER_ERROR);
		}
	}

	@Override
	@ApiOperation(value = "Update Azure Key Vault with data governance", nickname = "updateKeyVault", 
		notes = "Updates an Azure Key Vault's data governance fields. Note: Key Vault name cannot be changed as Azure does not support renaming.", 
		response = KeyVaultResponseVO.class, tags={ "fabric-workspaces", })
	@ApiResponses(value = { 
		@ApiResponse(code = 200, message = "Returns Key Vault data with success or failure messages", response = KeyVaultResponseVO.class),
		@ApiResponse(code = 400, message = "Bad request - validation failed or name change attempted."),
		@ApiResponse(code = 401, message = "Request does not have sufficient credentials."),
		@ApiResponse(code = 403, message = "Request is not authorized."),
		@ApiResponse(code = 404, message = "Key Vault not found."),
		@ApiResponse(code = 500, message = "Internal error") })
	@RequestMapping(value = "/fabric-workspaces/keyVault/{id}",
		produces = { "application/json" }, 
		consumes = { "application/json" },
		method = RequestMethod.PUT)
	public ResponseEntity<KeyVaultResponseVO> updateKeyVault(
			@ApiParam(value = "Key Vault ID to be updated", required=true) 
			@PathVariable("id") String id,
			@ApiParam(value = "Request body for Key Vault update with data governance fields (name cannot be changed)", required=true) 
			@Valid @RequestBody KeyVaultCreateRequestVO createRequestVO) {
		
		KeyVaultResponseVO responseVO = new KeyVaultResponseVO();
		GenericMessage errorMessage = new GenericMessage();
		KeyVaultVO vo = createRequestVO.getData();

		if (vo == null || vo.getKeyVaultName() == null) {
			log.error("Key Vault mandatory fields cannot be null");
			MessageDescription invalidMsg = new MessageDescription("Key Vault name cannot be null");
			errorMessage.setSuccess(HttpStatus.BAD_REQUEST.name());
			errorMessage.addErrors(invalidMsg);
			responseVO.setData(vo);
			responseVO.setResponses(errorMessage);
			return new ResponseEntity<>(responseVO, HttpStatus.BAD_REQUEST);
		}
		
		if (vo.getDivision() == null || vo.getDataClassification() == null
				|| vo.isHasPii() == null || vo.getDepartment() == null) {
			log.error("Key Vault mandatory data governance fields cannot be null");
			MessageDescription invalidMsg = new MessageDescription("Key Vault mandatory fields (division, dataClassification, hasPii, department) cannot be null");
			errorMessage.setSuccess(HttpStatus.BAD_REQUEST.name());
			errorMessage.addErrors(invalidMsg);
			responseVO.setData(vo);
			responseVO.setResponses(errorMessage);
			return new ResponseEntity<>(responseVO, HttpStatus.BAD_REQUEST);
		}

		vo.setId(id);

		try {
			log.info("Received request to update Key Vault: {}", vo.getKeyVaultName());
			return keyVaultService.updateKeyVault(vo);
		} catch (Exception e) {
			log.error("Failed to update Key Vault {} with exception: {}", id, e.getMessage(), e);
			errorMessage.setSuccess("FAILED");
			List<MessageDescription> errors = new ArrayList<>();
			MessageDescription error = new MessageDescription(
					"Failed to update the Key Vault due to an unexpected error. Please try again later.");
			errors.add(error);
			errorMessage.setErrors(errors);
			errorMessage.setWarnings(new ArrayList<>());
			responseVO.setData(null);
			responseVO.setResponses(errorMessage);
			return new ResponseEntity<>(responseVO, HttpStatus.INTERNAL_SERVER_ERROR);
		}
	}

	@Override
	@ApiOperation(value = "Delete Azure Key Vault", nickname = "deleteKeyVault",
		notes = "Deletes the Azure Key Vault resource and records the deletion details. Only the creator can delete it.",
		response = KeyVaultResponseVO.class, tags={ "fabric-workspaces", })
	@ApiResponses(value = {
		@ApiResponse(code = 200, message = "Returns the deleted Key Vault data with success or failure messages", response = KeyVaultResponseVO.class),
		@ApiResponse(code = 401, message = "Request does not have sufficient credentials."),
		@ApiResponse(code = 403, message = "Request is not authorized."),
		@ApiResponse(code = 404, message = "Key Vault not found."),
		@ApiResponse(code = 500, message = "Internal error") })
	@RequestMapping(value = "/fabric-workspaces/keyVault/{id}",
		produces = { "application/json" },
		method = RequestMethod.DELETE)
	public ResponseEntity<KeyVaultResponseVO> deleteKeyVault(
			@ApiParam(value = "Key Vault ID to be deleted", required=true)
			@PathVariable("id") String id) {

		KeyVaultResponseVO responseVO = new KeyVaultResponseVO();
		GenericMessage errorMessage = new GenericMessage();

		if (this.userStore.getUserInfo() == null || this.userStore.getVO() == null
				|| this.userStore.getVO().getId() == null
				|| "".equalsIgnoreCase(this.userStore.getVO().getId().trim())) {
			log.error("Unable to get user information from UserStore");
			errorMessage.setSuccess("FAILED");
			errorMessage.addErrors(new MessageDescription("Unable to identify the requesting user."));
			responseVO.setResponses(errorMessage);
			return new ResponseEntity<>(responseVO, HttpStatus.FORBIDDEN);
		}

		try {
			log.info("Received request to delete Key Vault with id: {}", id);
			return keyVaultService.deleteKeyVault(id);
		} catch (Exception e) {
			log.error("Failed to delete Key Vault {} with exception: {}", id, e.getMessage(), e);
			errorMessage.setSuccess("FAILED");
			errorMessage.addErrors(new MessageDescription(
					"Failed to delete the Key Vault due to an unexpected error. Please try again later."));
			responseVO.setData(null);
			responseVO.setResponses(errorMessage);
			return new ResponseEntity<>(responseVO, HttpStatus.INTERNAL_SERVER_ERROR);
		}
	}

	@Override
	@ApiOperation(value = "Get all Azure Key Vaults created by the authenticated user", nickname = "getAllKeyVaults", notes = "Retrieves all Azure Key Vaults created by the current user from the database with pagination support.", response = KeyVaultCollectionVO.class, tags = { "fabric-workspaces", })
	@ApiResponses(value = { 
			@ApiResponse(code = 200, message = "Successfully retrieved Key Vaults", response = KeyVaultCollectionVO.class),
			@ApiResponse(code = 204, message = "No Key Vaults found"),
			@ApiResponse(code = 401, message = "Request does not have sufficient credentials."),
			@ApiResponse(code = 403, message = "Request is not authorized."),
			@ApiResponse(code = 500, message = "Internal error", response = KeyVaultCollectionVO.class) })
	@RequestMapping(value = "/fabric-workspaces/keyVault",
		produces = { "application/json" },
		method = RequestMethod.GET)
	public ResponseEntity<KeyVaultCollectionVO> getAllKeyVaults(
			@ApiParam(value = "Page number from which listing should start. Offset. Example: 0") @Valid @RequestParam(value = "offset", required = false) Integer offset,
			@ApiParam(value = "Page size to limit the number of Key Vaults. Example: 15") @Valid @RequestParam(value = "limit", required = false) Integer limit) {

		if (this.userStore.getUserInfo() == null || this.userStore.getVO() == null || 
			this.userStore.getVO().getId() == null || "".equalsIgnoreCase(this.userStore.getVO().getId().trim())) {
			log.error("Unable to get user information from UserStore");
			return new ResponseEntity<>(null, HttpStatus.FORBIDDEN);
		}

		CreatedByVO requestUser = this.userStore.getVO();
		String createdBy = requestUser.getId();

		KeyVaultCollectionVO collection = new KeyVaultCollectionVO();
		
		int defaultLimit = 15;
		if (offset == null || offset < 0) {
			offset = 0;
		}
		if (limit == null || limit < 0) {
			limit = defaultLimit;
		}

		try {
			collection = keyVaultService.getAllKeyVaults(limit, offset, createdBy);
			HttpStatus responseCode = collection.getRecords() != null && !collection.getRecords().isEmpty() 
					? HttpStatus.OK 
					: HttpStatus.NO_CONTENT;
			return new ResponseEntity<>(collection, responseCode);
		} catch (Exception e) {
			log.error("Failed to retrieve Key Vaults with exception: {}", e.getMessage(), e);
			GenericMessage errorMessage = new GenericMessage();
			errorMessage.setSuccess("ERROR");
			List<MessageDescription> errors = new ArrayList<>();
			MessageDescription error = new MessageDescription("Failed to retrieve Key Vaults: " + e.getMessage());
			errors.add(error);
			errorMessage.setErrors(errors);
			collection.responses(errorMessage);
			return new ResponseEntity<>(collection, HttpStatus.INTERNAL_SERVER_ERROR);
		}
	}

	@Override
    @ApiOperation(value = "Search workspaces by name", nickname = "searchWorkspacesLov", notes = "Search and filter workspaces by name or other criteria. This endpoint is specifically designed for searching workspace records.", response = FabricWorkspacesCollectionVO.class, tags={ "lovs", })
    @ApiResponses(value = { 
        @ApiResponse(code = 200, message = "Returns search results", response = FabricWorkspacesCollectionVO.class),
        @ApiResponse(code = 204, message = "Search complete, no content found."),
        @ApiResponse(code = 400, message = "Bad request."),
        @ApiResponse(code = 401, message = "Request does not have sufficient credentials."),
        @ApiResponse(code = 403, message = "Request is not authorized."),
        @ApiResponse(code = 405, message = "Method not allowed"),
        @ApiResponse(code = 500, message = "Internal error") })
    @RequestMapping(value = "/lov/fabric-workspaces/search",
        produces = { "application/json" }, 
        consumes = { "application/json" },
        method = RequestMethod.GET)
    public ResponseEntity<FabricWorkspaceLovCollectionVO> searchWorkspacesLov(@NotNull @ApiParam(value = "Text to search workspaces by name", required = true) @Valid @RequestParam(value = "searchText", required = true) String searchText,@ApiParam(value = "page number from which listing of workspaces should start. Offset. Example 2") @Valid @RequestParam(value = "offset", required = false) Integer offset,@ApiParam(value = "page size to limit the number of workspaces, Example 15") @Valid @RequestParam(value = "limit", required = false) Integer limit,@ApiParam(value = "Sort workspaces by a given variable like name, createdOn", allowableValues = "name, createdOn") @Valid @RequestParam(value = "sortBy", required = false) String sortBy,@ApiParam(value = "Sort solutions based on the given order, example asc,desc", allowableValues = "asc, desc") @Valid @RequestParam(value = "sortOrder", required = false) String sortOrder) {
		
		FabricWorkspaceLovCollectionVO collection = new FabricWorkspaceLovCollectionVO();
		int defaultLimit = 15;
		if (offset == null || offset < 0)
			offset = 0;
		if (limit == null || limit < 0) {
			limit = defaultLimit;
		} else if (limit == 0) {
			limit = Integer.MAX_VALUE; 
		}

		if (searchText == null || searchText.trim().isEmpty()) {
			return new ResponseEntity<>(collection, HttpStatus.BAD_REQUEST);
		}
		FabricWorkspacesCollectionVO serviceResult = service.searchWorkspacesLov(limit, offset, searchText);
		if (serviceResult.getRecords() != null) {
			List<FabricWorkspaceLovVO> trimmed = serviceResult.getRecords().stream()
				.map(ws -> {
					FabricWorkspaceLovVO slim = new FabricWorkspaceLovVO();
					slim.setId(ws.getId());
					slim.setName(ws.getName());
					slim.setStatus(ws.getStatus());
					slim.setCreatedBy(ws.getCreatedBy());
					slim.setCreatedOn(ws.getCreatedOn());
					return slim;
				})
				.collect(Collectors.toList());
			collection.setRecords(trimmed);
			collection.setTotalCount(serviceResult.getTotalCount());
		}
		HttpStatus responseCode = collection.getRecords() != null && !collection.getRecords().isEmpty() 
			? HttpStatus.OK 
			: HttpStatus.NO_CONTENT;
		
		return new ResponseEntity<>(collection, responseCode);
	}

	
}

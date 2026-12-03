package com.daimler.data.service.fabric;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;

import jakarta.persistence.PersistenceException;
import jakarta.persistence.Query;

import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.daimler.data.application.auth.UserStore;
import com.daimler.data.application.client.AuthoriserClient;
import com.daimler.data.application.client.AzureManagementClient;
import com.daimler.data.application.client.CodeServerClient;
import com.daimler.data.application.client.FabricWorkspaceClient;
import com.daimler.data.application.client.RSAEncryptionUtil;
import com.daimler.data.assembler.ADAProjectsAssembler;
import com.daimler.data.assembler.DdxDataProductsDetailsAssembler;
import com.daimler.data.assembler.FabricWorkspaceAssembler;
import com.daimler.data.controller.FabricWorkspaceController;
import com.daimler.data.controller.exceptions.GenericMessage;
import com.daimler.data.controller.exceptions.MessageDescription;
import com.daimler.data.db.entities.ADAProjectsNsql;
import com.daimler.data.db.entities.AuthoriserRolesNsql;
import com.daimler.data.db.entities.DdxDataProductsDetailsNsql;
import com.daimler.data.db.entities.FabricWorkspaceNsql;
import com.daimler.data.db.json.ADAProjectDetails;
import com.daimler.data.db.json.DdxDataProductsDetail;
import com.daimler.data.db.json.DdxProduct;
import com.daimler.data.db.json.GroupDetails;
import com.daimler.data.db.json.Lakehouse;
import com.daimler.data.db.json.AuthoriserRoleDeatils;
import com.daimler.data.db.json.FabricWorkspaceStatus;
import com.daimler.data.db.json.UserDetails;
import com.daimler.data.db.repo.ddxDataProductsDetails.DdxDataProductsDetailsRepository;
import com.daimler.data.db.repo.fabric.FabricWorkspaceCustomRepository;
import com.daimler.data.db.repo.fabric.FabricWorkspaceRepository;
import com.daimler.data.db.repo.roles.AuthoriserRolesCustomRepository;
import com.daimler.data.db.repo.roles.AuthoriserRolesRepository;
import com.daimler.data.dto.adaProjects.ADAProjectDetailsCollectionVO;
import com.daimler.data.dto.adaProjects.ADAProjectDetailsVO;
import com.daimler.data.dto.fabric.AccessReviewDto;
import com.daimler.data.dto.fabric.AccountTypeDto;
import com.daimler.data.dto.fabric.AddGroupDto;
import com.daimler.data.dto.fabric.CreateDatasourceRequestDto;
import com.daimler.data.dto.fabric.CreateEntitlementRequestDto;
import com.daimler.data.dto.fabric.CreateLakehouseDto;
import com.daimler.data.dto.fabric.CreateRoleRequestDto;
import com.daimler.data.dto.fabric.CreateRoleResponseDto;
import com.daimler.data.dto.fabric.CreateCmkKeyResponseDto;
import com.daimler.data.dto.fabric.CreateWorkspaceDto;
import com.daimler.data.dto.fabric.CredentialDetailsDto;
import com.daimler.data.dto.fabric.DatasourceResponseDto;
import com.daimler.data.dto.fabric.EntiltlemetDetailsDto;
import com.daimler.data.dto.fabric.ErrorResponseDto;
import com.daimler.data.dto.fabric.FabricGroupsCollectionDto;
import com.daimler.data.dto.fabric.LakehouseCollectionDto;
import com.daimler.data.dto.fabric.LakehouseDto;
import com.daimler.data.dto.fabric.LakehouseResponseDto;
import com.daimler.data.dto.fabric.LakehouseS3ShortcutCollectionDto;
import com.daimler.data.dto.fabric.LakehouseS3ShortcutDto;
import com.daimler.data.dto.fabric.LakehouseS3ShortcutResponseDto;
import com.daimler.data.dto.fabric.MicrosoftGroupDetailDto;
import com.daimler.data.dto.fabric.MicrosoftGroupMemberCollectionDto;
import com.daimler.data.dto.fabric.MicrosoftGroupMembersDto;
import com.daimler.data.dto.fabric.ReviewerConfigDto;
import com.daimler.data.dto.fabric.S3CompatibleTargetDto;
import com.daimler.data.dto.fabric.ShortcutTargetDto;
import com.daimler.data.dto.fabric.UserRoleRequestDto;
import com.daimler.data.dto.fabric.WorkflowDefinitionDto;
import com.daimler.data.dto.fabric.WorkspaceDetailDto;
import com.daimler.data.dto.fabric.WorkspaceUpdateDto;
import com.daimler.data.dto.fabricWorkspace.AuthoriserRoleDetailsVO;
import com.daimler.data.dto.fabricWorkspace.MembersVO;
import com.daimler.data.dto.fabricWorkspace.CapacityVO;
import com.daimler.data.dto.fabricWorkspace.CmkKeyDetailsVO;
import com.daimler.data.dto.fabricWorkspace.CreateRoleRequestVO;
import com.daimler.data.dto.fabricWorkspace.CreatedByVO;
import com.daimler.data.dto.fabricWorkspace.CustomGroupNameCollectionVO;
import com.daimler.data.dto.fabricWorkspace.EntitlementDetailsVO;
import com.daimler.data.dto.fabricWorkspace.EntraGroupMembersVO;
import com.daimler.data.dto.fabricWorkspace.EntraGroupResponseVO;
import com.daimler.data.dto.fabricWorkspace.FabricLakehouseCreateRequestVO;
import com.daimler.data.dto.fabricWorkspace.FabricLakehouseVO;
import com.daimler.data.dto.fabricWorkspace.FabricShortcutsCollectionVO;
import com.daimler.data.dto.fabricWorkspace.FabricWorkspaceResponseVO;
import com.daimler.data.dto.fabricWorkspace.FabricWorkspaceRoleRequestVO;
import com.daimler.data.dto.fabricWorkspace.FabricWorkspaceStatusVO;
import com.daimler.data.dto.fabricWorkspace.FabricWorkspaceUpdateRequestVO;
import com.daimler.data.dto.fabricWorkspace.FabricWorkspaceVO;
import com.daimler.data.dto.tag.TagVO;
import com.daimler.data.dto.fabricWorkspace.FabricWorkspacesCollectionVO;
import com.daimler.data.dto.fabricWorkspace.GroupDetailsVO;
import com.daimler.data.dto.fabricWorkspace.RoleDetailsVO;
import com.daimler.data.util.AliceRoleCreationPolicy;
import com.daimler.data.dto.fabricWorkspace.RolesVO;
import com.daimler.data.dto.fabricWorkspace.DnaRoleCollectionVO;
import com.daimler.data.dto.fabricWorkspace.DnaRolesVO;
import com.daimler.data.dto.fabricWorkspace.ShortcutCreateRequestVO;
import com.daimler.data.dto.fabricWorkspace.ShortcutVO;
import com.daimler.data.service.common.BaseCommonService;
import com.daimler.data.util.ConstantsUtility;
import com.daimler.data.util.FabricWorkspaceUtility;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.daimler.data.service.tag.TagService;
import com.daimler.data.db.repo.adaProjects.ADAProjectsCustomRepository;
import com.daimler.data.db.repo.adaProjects.ADAProjectsCustomRepositoryImpl;
import com.daimler.data.application.client.PlanningITClient;
import com.daimler.data.dto.planningit.PlanningITApiItemVO;
import com.daimler.data.dto.fabricWorkspace.LeanIXDetailsVO;

import lombok.extern.slf4j.Slf4j;


@Service
@Slf4j
public class BaseFabricWorkspaceService extends BaseCommonService<FabricWorkspaceVO, FabricWorkspaceNsql, String> implements FabricWorkspaceService{

	@Autowired
	private FabricWorkspaceClient fabricWorkspaceClient;
	
	@Autowired
	private AzureManagementClient azureManagementClient;
	
	@Autowired
	private FabricWorkspaceCustomRepository customRepo;
	
	@Autowired
	private FabricWorkspaceRepository jpaRepo;

	@Autowired
	private AuthoriserRolesCustomRepository rolesCustomRepo;
	
	@Autowired
	private FabricWorkspaceAssembler assembler;

	@Autowired
	private DdxDataProductsDetailsRepository ddxDataProductsDetailsRepo;

	@Autowired
	private DdxDataProductsDetailsAssembler ddxDataProductsDetailsAssembler;

	@Autowired
	private TagService tagService;
	
	@Autowired
	private AuthoriserClient identityClient;

	@Autowired
	private CodeServerClient codeServerClient;
	
	@Autowired
	private RSAEncryptionUtil encryptionUtil;

	@Autowired
	private AuthoriserRolesRepository rolesJpaRepo;
	
	@Autowired
	private FabricWorkspaceUtility utility;

	@Autowired
	private UserStore userStore;

	@Autowired
	private ADAProjectsAssembler adaProjectsAssemblerssembler;

	@Autowired
	private ADAProjectsCustomRepository adaProjectsRepo;

	@Autowired
	private PlanningITClient planningITClient;


	@Value("${fabricWorkspaces.powerbiCapacityId}")
	private String powerbiCapacityId;

	@Value("${fabricWorkspaces.fabricCapacityId}")
	private String fabricCapacityId;
	
	@Value("${fabricWorkspaces.powerbiCapacityName}")
	private String powerbiCapacityName;

	@Value("${fabricWorkspaces.fabricCapacityName}")
	private String fabricCapacityName;
	
	@Value("${fabricWorkspaces.capacitySku}")
	private String capacitySku;
	
	@Value("${fabricWorkspaces.capacityRegion}")
	private String capacityRegion;
	
	@Value("${fabricWorkspaces.capacityState}")
	private String capacityState;
	
	@Value("${fabricWorkspaces.dnaGroupPrefix}")
	private String dnaGroupPrefix;
	
	@Value("${authoriser.community}")
	private String communityAvailability;
	
	@Value("${authoriser.accountTypes}")
	private String accountTypesConfig;
	
	@Value("${authoriser.workflowDefinitionId}")
	private String workflowDefinitionId;
	
	@Value("${authoriser.identityRoleUrl}")
	private String identityRoleUrl;
	
	
	@Value("${fabricWorkspaces.group.identifier}")
	private String onboardGroupIdenitifier;
	
	@Value("${fabricWorkspaces.group.displayName}")
	private String onboardGroupDisplayName;
	
	@Value("${fabricWorkspaces.subgroupPrefix}")
	private String subgroupPrefix;

	@Value("${aliceRoleAgreement.url}")
	private String aliceRoleAgreementUrl;
	
	@Value("${authoriser.applicationId}")
	private String applicationId;
	
	@Value("${fabricWorkspaces.shortcutNameprefix}")
	private String shortcutNameprefix;
	
	@Value("${fabricWorkspaces.shortcutLocation}")
	private String shortcutLocation;
	
	@Value("${fabricWorkspaces.datasource.credentialType}")
	private String datasourceCredentialType;
	
	@Value("${fabricWorkspaces.datasource.encryptedConnection}")
	private String datasourceEncryptedConnection;
	
	@Value("${fabricWorkspaces.datasource.encryptionAlgorithm}")
	private String datasourceEncryptionAlgorithm;
	
	@Value("${fabricWorkspaces.technicalUser.id}")
	private String fabricTechUserId;

	@Value("${aliceRoleCreation.retry.maxAttempts}")
	private int aliceRetryMaxAttempts;

	@Value("${aliceRoleCreation.retry.backoffMillis}")
	private long aliceRetryBackoffMillis;
	
	@Value("${authoriser.role.fabricRoleName}")
	private String fabricOperationsRoleName;

	@Value("${fabricWorkspaces.defaultFolders}")
	private String[] defaultFolders;

	@Value("${fabricWorkspaces.userRemoval.ignorePatterns}")
	private String[] userRemovalIgnorePatterns;

	public BaseFabricWorkspaceService() {
		super();
	}

	private SimpleDateFormat formatter = new SimpleDateFormat("yyyy-MM-dd");

	/**
	 * Sanitizes a role name for display by:
	 * - Replacing underscores with spaces
	 * - Replacing standalone hyphens (not surrounded by spaces) with spaces
	 */
	private String sanitizeRoleName(String rawName) {
		if (rawName == null || rawName.isEmpty()) {
			return rawName;
		}
		String name = rawName.replace("_", " ");
		// Replace hyphens that are not surrounded by spaces
		name = name.replaceAll("(?<! )-(?! )", " ");
		return name.trim().replaceAll(" +", " ");
	}

	private String toTitleCase(String input) {
		StringBuilder result = new StringBuilder();
		boolean capitalizeNext = true;
		for (char c : input.toCharArray()) {
			if (Character.isWhitespace(c)) {
				result.append(c);
				capitalizeNext = true;
			} else if (capitalizeNext) {
				result.append(Character.toUpperCase(c));
				capitalizeNext = false;
			} else {
				result.append(Character.toLowerCase(c));
			}
		}
		return result.toString();
	}

	private String sanitizeRoleId(String rawId) {
		if (rawId == null) {
			return rawId;
		}
		String uppercased = rawId.toUpperCase();
		String sanitized = uppercased.replaceAll("[^A-Z0-9._-]", "");
		// Strip leading chars that are not alphanumeric per regex ^[A-Z0-9]+
		sanitized = sanitized.replaceAll("^[^A-Z0-9]+", "");
		if (sanitized.isEmpty()) {
			return sanitized;
		}
		if (sanitized.length() > 201) {
			sanitized = sanitized.substring(0, 201);
		}
		return sanitized;
	}
	
	@Override
	@Transactional  
	public FabricWorkspacesCollectionVO getAllLov( int limit,  int offset) {
		FabricWorkspacesCollectionVO collectionVO = new FabricWorkspacesCollectionVO();
		List<FabricWorkspaceVO> vos = new ArrayList<>();
		List<FabricWorkspaceNsql> allEntities = customRepo.findAll(0,0);
		if (allEntities != null && !allEntities.isEmpty()) {
			for(FabricWorkspaceNsql entity : allEntities) {
//				try {
//					String id = entity.getId();
//					log.info("Fetched fabric project record from db successfully for id {} ", id);
//					WorkspaceDetailDto dtoFromFabric = fabricWorkspaceClient.getWorkspaceDetails(id);
//					if(dtoFromFabric!=null) {
//						if(dtoFromFabric.getErrorCode()!=null && ("WorkspaceNotFound".equalsIgnoreCase(dtoFromFabric.getErrorCode()) || "InsufficientPrivileges".equalsIgnoreCase(dtoFromFabric.getErrorCode()))) {
//								log.info("No fabric project with id {} found at Microsoft Fabric, WorkspaceNotFound error.", id);
//								jpaRepo.deleteById(id);
//								log.info("Project id {} not found in Microsoft Fabric, hence successfully removed from database.", id);
//						}else {
//							entity.getData().setName(dtoFromFabric.getDisplayName());
//							entity.getData().setDescription(dtoFromFabric.getDescription());
//							log.info("getAllLOV-record found-Updating- ID : {} Name : {} and Description : {}",id,dtoFromFabric.getDisplayName(),dtoFromFabric.getDescription());
//							jpaRepo.save(entity);
//							FabricWorkspaceVO updatedVO = assembler.toVo(entity);
//							vos.add(updatedVO);
//						}
//					}
//				}catch(Exception e) {
//					log.error("Failed to update Fabric workspace record of id {} during get all records",entity.getId());
//					FabricWorkspaceVO updatedVO = assembler.toVo(entity);
//					vos.add(updatedVO);
//				}
				if(	entity!=null && !ConstantsUtility.DELETED_STATE.equalsIgnoreCase(entity.getData().getStatus().getState())) {
					FabricWorkspaceVO updatedVO = assembler.toVo(entity);
					vos.add(updatedVO);
				}
			}
		}
		List<FabricWorkspaceVO> paginatedVOs = new ArrayList<>();
		int totalCount = 0;
		if(vos!=null && !vos.isEmpty()) {
			totalCount = vos.size();
			int newOffset = offset>vos.size() ? 0 : offset;
			if(limit==0)
				limit = vos.size();
			int newLimit = offset+limit > vos.size() ? vos.size() : offset+limit;
			paginatedVOs = vos.subList(newOffset, newLimit);
		}
		collectionVO.setRecords(paginatedVOs);
		collectionVO.setTotalCount(totalCount);
		return collectionVO;
	}

	@Override
	@Transactional
	public FabricWorkspacesCollectionVO getAll( int limit,  int offset, String user, List<String> allEntitlementsList, Boolean isTechnicalUser) {
		FabricWorkspacesCollectionVO collectionVO = new FabricWorkspacesCollectionVO();
		List<FabricWorkspaceVO> vos = new ArrayList<>();
		List<FabricWorkspaceNsql> allEntities = customRepo.findAll(0,0);
		List<FabricWorkspaceNsql> filteredEntities = new ArrayList<>();
		CreatedByVO requestedUser = userStore.getVO();
		if(allEntities!=null && !allEntities.isEmpty()) {
			if(user!=null && !"".equalsIgnoreCase(user.trim())){
				for(FabricWorkspaceNsql existingEntity : allEntities) {
					if(existingEntity!=null && !ConstantsUtility.DELETED_STATE.equalsIgnoreCase(existingEntity.getData().getStatus().getState())) {
						if(isTechnicalUser){
							String initiatedBy = Optional.ofNullable(existingEntity.getData().getInitiatedBy()).orElse("");
							if(user.equalsIgnoreCase(initiatedBy)){
								filteredEntities.add(existingEntity);
							}
						}else{
							List<String> filteredEntitlements = new ArrayList<>();
							if(allEntitlementsList!=null && !allEntitlementsList.isEmpty()) {
								filteredEntitlements = allEntitlementsList.stream().filter(n-> n.startsWith(applicationId + "." + subgroupPrefix ) && n.contains(existingEntity.getId())).collect(Collectors.toList());
							}
							String creatorId = existingEntity.getData().getCreatedBy().getId();
							if(!(!user.equalsIgnoreCase(creatorId) && (filteredEntitlements==null || filteredEntitlements.isEmpty()))) {
								filteredEntities.add(existingEntity);
							}
						}
					}
				}
			}else {
				filteredEntities.addAll(allEntities);
			}
		}
		if (filteredEntities != null && !filteredEntities.isEmpty()) {
			for(FabricWorkspaceNsql entity : filteredEntities) {
//				try {
//					String id = entity.getId();
//					log.info("Fetched fabric project record from db successfully for id {} ", id);
//					WorkspaceDetailDto dtoFromFabric = fabricWorkspaceClient.getWorkspaceDetails(id);
//					if(dtoFromFabric!=null) {
//						if(dtoFromFabric.getErrorCode()!=null && ("WorkspaceNotFound".equalsIgnoreCase(dtoFromFabric.getErrorCode()) || "InsufficientPrivileges".equalsIgnoreCase(dtoFromFabric.getErrorCode()))) {
//								log.info("No fabric project with id {} found at Microsoft Fabric, WorkspaceNotFound error.", id);
//								jpaRepo.deleteById(id);
//								log.info("Project id {} not found in Microsoft Fabric, hence successfully removed from database.", id);
//						}else {
//							entity.getData().setName(dtoFromFabric.getDisplayName());
//							entity.getData().setDescription(dtoFromFabric.getDescription());
//							log.info("getAll-record found-Updating- ID : {} Name : {} and Description : {}",id,dtoFromFabric.getDisplayName(),dtoFromFabric.getDescription());
//							jpaRepo.save(entity);
//							FabricWorkspaceVO updatedVO = assembler.toVo(entity);
//							vos.add(updatedVO);
//						}
//					}
//				}catch(Exception e) {
//					log.error("Failed to update Fabric workspace record of id {} during get all records",entity.getId());
//					FabricWorkspaceVO updatedVO = assembler.toVo(entity);
//					vos.add(updatedVO);
//				}
				String userRole = "";
				if(! requestedUser.getId().equalsIgnoreCase(entity.getData().getCreatedBy().getId())){
					List<String> filteredEntitlements = allEntitlementsList.stream().filter(n-> n.startsWith(applicationId + "." + subgroupPrefix ) && n.contains(entity.getId())).collect(Collectors.toList());
					userRole = utility.getUserRole(filteredEntitlements);
				}else{
					userRole = ConstantsUtility.PERMISSION_OWNER;
				}
				FabricWorkspaceVO updatedVO = assembler.toVo(entity);
				updatedVO.setUserRole(userRole);
				vos.add(updatedVO);
			}
		}
		List<FabricWorkspaceVO> paginatedVOs = new ArrayList<>();
		int totalCount = 0;
		if(vos!=null && !vos.isEmpty()) {
			totalCount = vos.size();
			int newOffset = offset>vos.size() ? 0 : offset;
			if(limit == 0) {
				limit = totalCount;
			}
			int newLimit = offset+limit > vos.size() ? vos.size() : offset+limit;
			paginatedVOs = vos.subList(newOffset, newLimit);
		}
		collectionVO.setRecords(paginatedVOs);
		collectionVO.setTotalCount(totalCount);
		return collectionVO;
	}

	@Override
	public Long getCount(String user) {
		return customRepo.getTotalCount(user);
	}
	
	@Override
	@Transactional
	public FabricWorkspaceVO getById(String id) {
		FabricWorkspaceVO voFromDb =  super.getById(id);
		log.info("Fetched fabric project record from db successfully for id {} ", id);
//		WorkspaceDetailDto dtoFromFabric = fabricWorkspaceClient.getWorkspaceDetails(id);
//		if(dtoFromFabric!=null) {
//			if(dtoFromFabric.getErrorCode()!=null && ("WorkspaceNotFound".equalsIgnoreCase(dtoFromFabric.getErrorCode()) || "InsufficientPrivileges".equalsIgnoreCase(dtoFromFabric.getErrorCode()))) {
//				log.info("No fabric project with id {} found at Microsoft Fabric, WorkspaceNotFound error.", id);
//				try{
//					jpaRepo.deleteById(id);
//					log.info("Project id {} not found in Microsoft Fabric, hence successfully removed from database.", id);
//				}catch(Exception e) {
//					log.error("Project id {} not found in Microsoft Fabric. Failed to remove from database, will remove in next fetch", id);
//				}
//				return null;
//			}
//			log.info("getbyid-record found-Updating- ID : {} Name : {} and Description : {}",id,dtoFromFabric.getDisplayName(),dtoFromFabric.getDescription());
//			voFromDb.setName(dtoFromFabric.getDisplayName());
//			voFromDb.setDescription(dtoFromFabric.getDescription());
			try {
				LakehouseCollectionDto lakehousesCollection = fabricWorkspaceClient.listLakehouses(id);
				if(lakehousesCollection!=null && lakehousesCollection.getValue()!=null && !lakehousesCollection.getValue().isEmpty()) {
					List<LakehouseDto> value = lakehousesCollection.getValue();
					List<FabricLakehouseVO> lakehouseVOs = new ArrayList<>();
					lakehouseVOs = value.stream().map(n -> assembler.toLakehouseVOFromDto(n)).collect(Collectors.toList());
					voFromDb.setLakehouses(lakehouseVOs);
					updateWorkspaceLakehouses(id, lakehouseVOs);
				}
				log.info("Successfully updated latest displayName and description from Fabric to Database for project id {}", id);
			}catch(Exception e) {
				log.error("Failed to update latest displayName and description from Fabric to Database for project id {}, with error {} . Will be updated in next fetch", id, e.getMessage());
			}
//		}
		// Enrich ddxPublishedLakeHouseDetails with full product data from ddx_dataProducts_details_nsql
		enrichDdxPublishedLakeHouseDetails(voFromDb);
		return voFromDb;
	}

	@Override
	@Transactional
	public void updateWorkspaceStatusAndDetails(String id, FabricWorkspaceStatusVO status, String name, String description) {
		Optional<FabricWorkspaceNsql> entityOptional = jpaRepo.findById(id);
		if(!entityOptional.isPresent() || entityOptional.get().getData() == null) {
			log.warn("Workspace {} not found while updating status and details", id);
			return;
		}
		FabricWorkspaceNsql entity = entityOptional.get();
		FabricWorkspaceStatus updatedStatus = assembler.toWorkspaceStatus(status);
		if(Objects.equals(entity.getData().getStatus(), updatedStatus)
				&& Objects.equals(entity.getData().getName(), name)
				&& Objects.equals(entity.getData().getDescription(), description)) {
			log.info("No workspace status or details change detected for {}", id);
			return;
		}
		entity.getData().setStatus(updatedStatus);
		entity.getData().setName(name);
		entity.getData().setDescription(description);
		jpaRepo.save(entity);
		log.info("Persisted workspace status and details for {}: state={}, roles={}, entitlements={}",
				id, updatedStatus.getState(),
				updatedStatus.getRoles() != null ? updatedStatus.getRoles().size() : 0,
				updatedStatus.getEntitlements() != null ? updatedStatus.getEntitlements().size() : 0);
	}

	@Override
	@Transactional
	public void updateWorkspaceGroupsAndDetails(String id, List<GroupDetailsVO> groups, String name, String description) {
		Optional<FabricWorkspaceNsql> entityOptional = jpaRepo.findById(id);
		if(!entityOptional.isPresent() || entityOptional.get().getData() == null) {
			log.warn("Workspace {} not found while updating groups and details", id);
			return;
		}
		FabricWorkspaceNsql entity = entityOptional.get();
		List<GroupDetails> updatedGroups = assembler.toGroupDetails(groups);
		List<GroupDetails> currentGroups =
				entity.getData().getStatus() != null
						? entity.getData().getStatus().getMicrosoftGroups()
						: null;
		if(Objects.equals(currentGroups, updatedGroups)
				&& Objects.equals(entity.getData().getName(), name)
				&& Objects.equals(entity.getData().getDescription(), description)) {
			log.info("No workspace groups or details change detected for {}", id);
			return;
		}
		if(entity.getData().getStatus() == null) {
			entity.getData().setStatus(new FabricWorkspaceStatus());
		}
		entity.getData().getStatus().setMicrosoftGroups(updatedGroups);
		entity.getData().setName(name);
		entity.getData().setDescription(description);
		jpaRepo.save(entity);
		log.info("Persisted workspace groups for {}: count={}", id, updatedGroups.size());
	}

	@Override
	@Transactional
	public void updateWorkspaceLakehouses(String id, List<FabricLakehouseVO> lakehouses) {
		Optional<FabricWorkspaceNsql> entityOptional = jpaRepo.findById(id);
		if(!entityOptional.isPresent() || entityOptional.get().getData() == null) {
			log.warn("Workspace {} not found while updating lakehouses", id);
			return;
		}
		FabricWorkspaceNsql entity = entityOptional.get();
		List<Lakehouse> updatedLakehouses =
				assembler.toLakehouses(lakehouses);
		if(Objects.equals(entity.getData().getLakehouses(), updatedLakehouses)) {
			log.info("No workspace lakehouse change detected for {}", id);
			return;
		}
		entity.getData().setLakehouses(updatedLakehouses);
		jpaRepo.save(entity);
		log.info("Persisted workspace lakehouses for {}: count={}", id, updatedLakehouses.size());
	}

	/**
	 * Replaces the lakehouse ID strings in ddxPublishedLakeHouseDetails with
	 * enriched objects containing lakeHouseId and dataProducts from the
	 * ddx_dataProducts_details_nsql table.
	 */
	private void enrichDdxPublishedLakeHouseDetails(FabricWorkspaceVO vo) {
		if (vo == null || vo.getDdxPublishedLakeHouseDetails() == null || vo.getDdxPublishedLakeHouseDetails().isEmpty()) {
			return;
		}
		try {
			List<Object> enrichedList = new ArrayList<>();
			for (Object item : vo.getDdxPublishedLakeHouseDetails()) {
				String lakehouseId = (item instanceof String) ? (String) item : String.valueOf(item);
				Optional<DdxDataProductsDetailsNsql> detailOpt = ddxDataProductsDetailsRepo.findById(lakehouseId);
				Map<String, Object> lakehouseEntry = new LinkedHashMap<>();
				lakehouseEntry.put("lakeHouseId", lakehouseId);
				if (detailOpt.isPresent()) {
					DdxDataProductsDetail data = detailOpt.get().getData();
					if (data != null && data.getDdxProducts() != null) {
						lakehouseEntry.put("dataProducts", data.getDdxProducts().stream()
							.map(ddxDataProductsDetailsAssembler::toVo)
							.collect(Collectors.toList()));
					} else {
						lakehouseEntry.put("dataProducts", new ArrayList<>());
					}
				} else {
					lakehouseEntry.put("dataProducts", new ArrayList<>());
				}
				enrichedList.add(lakehouseEntry);
			}
			vo.setDdxPublishedLakeHouseDetails(enrichedList);
		} catch (Exception e) {
			log.error("Failed to enrich ddxPublishedLakeHouseDetails for workspace {}: {}", vo.getId(), e.getMessage(), e);
		}
	}

	@Override
	@Transactional
	public ResponseEntity<FabricWorkspaceResponseVO> createWorkspace(FabricWorkspaceVO vo) {
		FabricWorkspaceResponseVO responseData = new FabricWorkspaceResponseVO();
		GenericMessage responseMessage = new GenericMessage();
		List<MessageDescription> errors = new ArrayList<>();
		List<MessageDescription> warnings = new ArrayList<>();
		populateLeanIXDetailsFromProject(vo);
		CreateWorkspaceDto createRequest = new CreateWorkspaceDto();
		createRequest.setDescription(vo.getDescription());
		createRequest.setDisplayName(vo.getName());
		CapacityVO capacityVO = new CapacityVO();

		try {
			WorkspaceDetailDto createResponse = fabricWorkspaceClient.createWorkspace(createRequest);
			if(createResponse!=null ) {
				if(createResponse.getErrorCode() != null ) {
					MessageDescription message = new MessageDescription();
					message.setMessage("Failed to create workspace. Error is : " + createResponse.getMessage());
					errors.add(message);
					responseMessage.setErrors(errors);
					responseMessage.setSuccess("FAILED");
					responseData.setData(vo);
					responseData.setResponses(responseMessage);
					log.error("Error occurred:{} while creating fabric workspace project {} ", createResponse.getErrorCode(), vo.getName());
					if("409".equalsIgnoreCase(createResponse.getErrorCode())) {
						FabricWorkspaceVO dnaDBWorkspace = this.getByUniqueliteral("name", vo.getName());
						if(vo.getInitiatedBy() == null || (vo.getInitiatedBy() != null && !FabricWorkspaceController.isTechnicalUser(vo.getInitiatedBy())) || dnaDBWorkspace != null) {
							message.setMessage("Failed to create workspace. A workspace with the same name already exists. Please choose a different name.");
							return new ResponseEntity<>(responseData, HttpStatus.CONFLICT);
						}
						log.info("Technical user {} attemped to create a workspace with name already exists, this case if getting considered as Spire user trying to add an already created workspace to the Dna DB hance the process will be allowed to ");
						WorkspaceDetailDto existingWorkspaceDto = fabricWorkspaceClient.getWorkspaceDetailsByName(vo.getName());
						if(existingWorkspaceDto != null){
							createResponse.setId(existingWorkspaceDto.getId());
							createResponse.setDisplayName(existingWorkspaceDto.getDisplayName());
							createResponse.setDescription(existingWorkspaceDto.getDescription());
							createResponse.setType(existingWorkspaceDto.getType());
							createResponse.setMessage(null);
							createResponse.setErrorCode(null);
							capacityVO.setId(existingWorkspaceDto.getCapacityId());
						} else {
							log.error("Failed to fetch the workspace details as it is not visible in the service principal scope, please add the service principal and try again!");
							message.setMessage("Failed to create workspace. The workspace is not visible in the scope of service principal, please add the service princial to the workspace and try again!");
							errors.add(message);
							return new ResponseEntity<>(responseData, HttpStatus.INTERNAL_SERVER_ERROR);
						}
					}else if("429".equalsIgnoreCase(createResponse.getErrorCode())){
						return new ResponseEntity<>(responseData, HttpStatus.TOO_MANY_REQUESTS);
					}else{
						return new ResponseEntity<>(responseData, HttpStatus.INTERNAL_SERVER_ERROR);
					}
				}
				if(createResponse.getId()!=null) {
					log.info("created fabric workspace project {} successfully with id {}", vo.getName(), createResponse.getId());
					GenericMessage addUserResponse = fabricWorkspaceClient.addUser(createResponse.getId(), vo.getCreatedBy().getEmail());
					if(addUserResponse == null || !"SUCCESS".equalsIgnoreCase(addUserResponse.getSuccess())) {
						log.error("Failed to add user {} to workspace {}", vo.getCreatedBy().getEmail(), createResponse.getId());
						boolean workspaceDeleted = false;
						try {
							ErrorResponseDto deleteResponse = fabricWorkspaceClient.deleteWorkspace(createResponse.getId());
							workspaceDeleted = deleteResponse == null || deleteResponse.getMessage() == null;
							if(workspaceDeleted) {
								log.info("Successfully rolled back fabric workspace project {} with id {}", vo.getName(), createResponse.getId());
							}else {
								log.error("Failed to roll back fabric workspace project {} with id {}: {}", vo.getName(), createResponse.getId(), deleteResponse.getMessage());
							}
						}catch(Exception e) {
							log.error("Failed to roll back fabric workspace project {} with id {}", vo.getName(), createResponse.getId(), e);
						}
						MessageDescription message = new MessageDescription();
						if(workspaceDeleted) {
							message.setMessage("Workspace " + vo.getName() + " was not created because the owner could not be added. The name is free to retry.");
						}else {
							message.setMessage("Failed to add user to workspace " + vo.getName() + ". A leftover workspace may exist. Please contact Admin.");
						}
						errors.add(message);
						responseMessage.setErrors(errors);
						responseMessage.setSuccess("FAILED");
						responseData.setData(vo);
						responseData.setResponses(responseMessage);
						return new ResponseEntity<>(responseData, HttpStatus.INTERNAL_SERVER_ERROR);
					}else {
						log.info("Successfully added  user {} to workspace {} ", vo.getCreatedBy().getEmail(), createResponse.getId());
					}
					this.createDefaultFolders(createResponse.getId());
					if (vo.getDivision() != null && "fc".equalsIgnoreCase(vo.getDivision())) {
						AddGroupDto addGroupDto = new AddGroupDto();
						addGroupDto.setDisplayName(onboardGroupDisplayName);
						addGroupDto.setIdentifier(onboardGroupIdenitifier);
						addGroupDto.setPrincipalType("Group");
						addGroupDto.setGroupUserAccessRight("Admin");
						GenericMessage addGroupResponse = fabricWorkspaceClient.addGroup(createResponse.getId(),
								addGroupDto);
						if (addGroupResponse == null || !"SUCCESS".equalsIgnoreCase(addGroupResponse.getSuccess())) {
							log.error("Failed to add default group to workspace {}", createResponse.getId());
							MessageDescription message = new MessageDescription();
							message.setMessage("Failed to add default group to created workspace " + vo.getName()
									+ ". Please add Default Group to your workspace manually or contact Admin.");
							warnings.add(message);
						} else {
							log.info("Successfully added  default Group to workspace {} ", createResponse.getId());
						}
					}
					FabricWorkspaceVO data = new FabricWorkspaceVO();
					BeanUtils.copyProperties(vo, data);
					data.setId(createResponse.getId());
					data.setHasPii(vo.isHasPii());
					boolean isPowerBI = vo.getSubscription() != null && vo.getSubscription().name().equalsIgnoreCase("PowerBI");
					
					if(capacityVO.getId() != null){
						com.daimler.data.dto.adaProjects.CapacityVO workspaceAssignedCapacity = fabricWorkspaceClient.getCapacityDetails(capacityVO.getId());
						if(workspaceAssignedCapacity != null){
							capacityVO.setName(workspaceAssignedCapacity.getName());
							capacityVO.setRegion(workspaceAssignedCapacity.getRegion());
							capacityVO.setSku(workspaceAssignedCapacity.getSku());
							capacityVO.setState(workspaceAssignedCapacity.getState());
						}
					} else {
						updateFabricWorkspaceCapacity(data, capacityVO);

						if(capacityVO.getId().equals(fabricCapacityId) && vo.getProjectId() != null && !vo.getProjectId().isEmpty()){
							String capacityFallbackMessage = String.format(
									"Failed to find the project with id %s in ADA projects, default fabric capacity %s was assigned to workspace %s instead of project specific capacity.",
									vo.getProjectId(), fabricCapacityId, createResponse.getId());
							log.error(capacityFallbackMessage);
							warnings.add(new MessageDescription(capacityFallbackMessage));
						}

						ErrorResponseDto assignCapacityResponse = fabricWorkspaceClient.assignCapacity(createResponse.getId(), data.getCapacity().getId());
						if(assignCapacityResponse!=null && assignCapacityResponse.getErrorCode()!=null && 
						("500".equalsIgnoreCase(assignCapacityResponse.getErrorCode()) || "Failed".equalsIgnoreCase(assignCapacityResponse.getErrorCode()))) {
							data.setCapacity(null);
							log.error("Failed to assign capacity, please reassign or update workspace to assign capacity automatically.");
							errors.add(new MessageDescription("Failed to assign capacity, please contact the ADA team for the capacity assignment."));
						}
					}
					
					data.setCapacity(capacityVO);
					updateTags(data);
					FabricWorkspaceStatusVO currentStatus = new FabricWorkspaceStatusVO();
					currentStatus.setState(ConstantsUtility.INPROGRESS_STATE);
					String creatorId = vo.getCreatedBy().getId();

					data.setStatus(currentStatus);
					//data.setStatus(this.processWorkspaceUserManagement(currentStatus, vo.getName(), creatorId,createResponse.getId(), vo.getCustomGroupName()));
					if(!isPowerBI) {
							data.setCmkDetails(new CmkKeyDetailsVO().cmkKey(null).cmkKeyCreated(false).cmkKeyAssign(false));
							CreateCmkKeyResponseDto cmkKeyResponse = azureManagementClient.createWorkSpaceCmkKey(createResponse.getId());

							if(cmkKeyResponse != null && cmkKeyResponse.getKeyId() != null) {
								String cmkKeyId = cmkKeyResponse.getKeyId();
								boolean cmkKeyCreated = cmkKeyResponse.getCmkFlag();
								boolean cmkKeyAssinged = false;
								log.info("cmkKeyCreated :"+cmkKeyCreated+" cmkKeyAssinged :" +cmkKeyAssinged);

								if(cmkKeyCreated) {
									cmkKeyAssinged = azureManagementClient.assignCmkKeyToWorkspace(createResponse.getId(), cmkKeyId);
									if(cmkKeyAssinged) {
										log.info("Successfully assigned CMK key for workspace {} ", createResponse.getId());
									} else {
										log.error("Failed to assign CMK key for workspace {} ", createResponse.getId());
									}
								} else {
									log.error("Failed to create CMK key for workspace {} ", createResponse.getId());
								}

								log.info("cmkKeyCreated :"+cmkKeyCreated+" cmkKeyAssinged :" +cmkKeyAssinged);
								data.setCmkDetails(
									new CmkKeyDetailsVO()
										.cmkKey(cmkKeyId)
										.cmkKeyCreated(cmkKeyCreated)
										.cmkKeyAssign(cmkKeyAssinged)
								);
								log.info("cmk key details :" + data.getCmkDetails().toString());

							} else {
								log.error("Failed to create CMK key for workspace {} ", createResponse.getId());
								MessageDescription message = new MessageDescription();
								message.setMessage("Failed to create CMK key for created workspace " + vo.getName() + ". Please contact Admin.");
								warnings.add(message);
							}
							
					}
					FabricWorkspaceVO savedRecord = null;
					try{
						savedRecord = super.create(data);  
					}catch(Exception e) {
						ObjectMapper mapper = new ObjectMapper();
						log.error("Failed to save record to db after processing usermanagement successfully for a new fabric record with data {}", mapper.writeValueAsString(data));
					}
					log.info("created workspace project {} with id {} saved to database successfully", vo.getName(), createResponse.getId());
					//fabricWorkspaceClient.provisionWorkspace(createResponse.getId());
					
					// try {
					// 	String ownerId = vo.getCreatedBy().getId();
					// 	Date validFromDate = vo.getCreatedOn();
					// 	String validFrom = formatter.format(validFromDate);
					// 	Calendar calendar = Calendar.getInstance();
				    //     calendar.setTime(validFromDate);
				    //     calendar.add(Calendar.YEAR, 1);
				    //     Date validToDate = calendar.getTime();
					// 	String validTo = formatter.format(validToDate);
					// 	UserRoleRequestDto roleRequestDto = new UserRoleRequestDto();
					// 	roleRequestDto.setReason("Onboarding owner to role to enable fabric operations.");
					// 	roleRequestDto.setValidTo(validTo);
					// 	roleRequestDto.setValidFrom(validFrom);
					// 	HttpStatus status = identityClient.RequestRoleForUser(roleRequestDto, ownerId, fabricOperationsRoleName);
					// 	if(status.is2xxSuccessful()){
				    //         log.info("Successfully onboarded owner {} of workspace {} : {} to role {} for enabling fabric operations", ownerId, vo.getId(), vo.getName(), fabricOperationsRoleName);
				    //     }else {
				    //     	log.error("Failed to onboarded owner {} of workspace {} : {} to role {} for enabling fabric operations", ownerId, vo.getId(), vo.getName(), fabricOperationsRoleName);
				    //     }
					// }catch(Exception e) {
					// 	log.error("Failed to onboard owner of workspace {} : {} to role {} ",vo.getId(),vo.getName(),fabricOperationsRoleName);
					// }
					responseData.setData(savedRecord);
					responseMessage.setSuccess("SUCCESS");
					responseMessage.setErrors(errors);
					responseMessage.setWarnings(warnings);
					responseData.setResponses(responseMessage);
					return new ResponseEntity<>(responseData, HttpStatus.CREATED);
				}
				
			}
		}catch(Exception e) {
			GenericMessage failedResponse = new GenericMessage();
			List<MessageDescription> messages = new ArrayList<>();
			MessageDescription message = new MessageDescription();
			message.setMessage("Failed to create workspace due to internal error");
			messages.add(message);
			failedResponse.addErrors(message);
			failedResponse.setSuccess("FAILED");
			responseData.setData(vo);
			responseData.setResponses(failedResponse);
			log.error("Exception occurred:{} while creating fabric workspace project {} ", e.getMessage(), vo.getName());
			return new ResponseEntity<>(responseData, HttpStatus.INTERNAL_SERVER_ERROR);
		}
		GenericMessage failedResponse = new GenericMessage();
		List<MessageDescription> messages = new ArrayList<>();
		MessageDescription message = new MessageDescription();
		message.setMessage("Failed to create workspace due to internal error. Empty response from Fabric create workspace");
		messages.add(message);
		failedResponse.addErrors(message);
		failedResponse.setSuccess("FAILED");
		responseData.setData(vo);
		responseData.setResponses(failedResponse);
		log.error("Empty response for create workspace from fabric. Failed while creating fabric workspace project {} ", vo.getName());
		return new ResponseEntity<>(responseData, HttpStatus.INTERNAL_SERVER_ERROR);
		
	}
	
	@Override
	public CreateEntitlementRequestDto prepareEntitlementCreateRequestDto(String workspaceName, String workspaceId, String permissionName) {
		CreateEntitlementRequestDto entitlementRequestDto = new CreateEntitlementRequestDto();
		entitlementRequestDto.setType(ConstantsUtility.ENTITLEMENT_TYPE);
		entitlementRequestDto.setEntitlementId(subgroupPrefix +  workspaceId + "_" + permissionName);
		entitlementRequestDto.setDisplayName(subgroupPrefix + workspaceId + "_" + permissionName);
		entitlementRequestDto.setDescription("Entitlement for workspace " + workspaceName + " for " + permissionName + " Privileges");
		entitlementRequestDto.setDataClassification(ConstantsUtility.DATACLASSIFICATION_CONFIDENTIAL);
		entitlementRequestDto.setDataClassificationInherited(false);
		entitlementRequestDto.setConnectivity(false);
		if (accountTypesConfig != null && !accountTypesConfig.trim().isEmpty()) {
			entitlementRequestDto.setMapAsEidGroup(true);
			List<AccountTypeDto> accountTypes = new ArrayList<>();
			for (String accountType : accountTypesConfig.split(",")) {
				String[] parts = accountType.trim().split(":");
				if (parts.length == 2) {
					accountTypes.add(new AccountTypeDto(parts[0].trim(), parts[1].trim()));
				}
			}
			entitlementRequestDto.setAccountTypes(accountTypes);
		}
		return entitlementRequestDto;
	}
	
	@Override
	public EntitlementDetailsVO callEntitlementCreate(String workspaceName, String workspaceId, String permissionName) {
		CreateEntitlementRequestDto createRequestDto = this.prepareEntitlementCreateRequestDto(workspaceName, workspaceId, permissionName);
		EntitlementDetailsVO requestedEntitlement = new EntitlementDetailsVO();
		requestedEntitlement.setDisplayName(subgroupPrefix +  workspaceId + "_" + permissionName);
		requestedEntitlement.setState(ConstantsUtility.PENDING_STATE);
		try {
			log.info("Calling identity management system to add entitlement {} for workspace {} ", subgroupPrefix  + workspaceId + "_" + permissionName, workspaceName);
			EntiltlemetDetailsDto getResponse = identityClient.getEntitlement(createRequestDto.getDisplayName());
			if(getResponse!=null && getResponse.getUuid()!=null) {
				requestedEntitlement.setEntitlementId(getResponse.getEntitlementId());
				requestedEntitlement.setState(ConstantsUtility.CREATED_STATE);
				log.info("Called identity management system to get entitlement {} for workspace {} . Entitlement fetched successfully with id {} ", workspaceName + "_" +  permissionName, workspaceName, getResponse.getUuid());
				return requestedEntitlement;
			}
			EntiltlemetDetailsDto entitlementCreateResponse = identityClient.createEntitlement(createRequestDto);
			if(entitlementCreateResponse!=null && entitlementCreateResponse.getEntitlementId()!=null) {
				requestedEntitlement.setEntitlementId(entitlementCreateResponse.getEntitlementId());
				requestedEntitlement.setState(ConstantsUtility.CREATED_STATE);
				log.info("Called identity management system to add entitlement {} for workspace {} . Entitlement created successfully with id {} ", subgroupPrefix +  workspaceId + "_" + permissionName, workspaceName, entitlementCreateResponse.getEntitlementId());
			}else {
				requestedEntitlement.setState(ConstantsUtility.FAILED_STATE);
				log.info("Called identity management system to add entitlement {} for workspace {} . Entitlement creat failed with unknown error", subgroupPrefix  + workspaceId + "_" + permissionName, workspaceName);
			}
		}catch(Exception e) {
			requestedEntitlement.setState(ConstantsUtility.FAILED_STATE);
			log.error("Called identity management system to add entitlement {} for workspace {} . Failed to create entitlement with error {} ", subgroupPrefix +  workspaceId + "_" + permissionName, workspaceName, e.getMessage());
		}
		return requestedEntitlement;
	}
	
	@Override
	public CreateRoleRequestDto prepareRoleCreateRequestDto(String workspaceName, String permissionName) {
		String[] communityAvailabilitySplits = communityAvailability.split(",");
		AccessReviewDto accessReview = new AccessReviewDto();
		accessReview.setEnabled(true);
		accessReview.setStartDate(formatter.format(new Date()));
		List<ReviewerConfigDto> reviewersConfig = new ArrayList<>();
		for (String community : communityAvailabilitySplits) {
			ReviewerConfigDto roleApprover = new ReviewerConfigDto();
			roleApprover.setType("ROLE_APPROVER");
			roleApprover.setUserCommunity(community.trim());
			reviewersConfig.add(roleApprover);
		}
		accessReview.setReviewerConfigs(reviewersConfig);
		
		WorkflowDefinitionDto workflow = new WorkflowDefinitionDto();
		workflow.setId(Integer.valueOf(workflowDefinitionId));
		
		CreateRoleRequestDto adminRoleRequestDto = new CreateRoleRequestDto();
		adminRoleRequestDto.setAccessReview(accessReview);
		
		adminRoleRequestDto.setCommunityAvailability(Arrays.asList(communityAvailabilitySplits));
		adminRoleRequestDto.setDataClassification("CONFIDENTIAL");
		adminRoleRequestDto.setDefaultValidityType("OPTIONAL");
		adminRoleRequestDto.setDeprovisioning(false);
		adminRoleRequestDto.setDescription(permissionName +" role for workspace " + workspaceName);
		adminRoleRequestDto.setDynamic(false);
		adminRoleRequestDto.setGlobalCentralAvailable(true);
		adminRoleRequestDto.setId(sanitizeRoleId((workspaceName + "_" +  permissionName).replace(" ", "")));
		adminRoleRequestDto.setJobTitle(false);
		adminRoleRequestDto.setMarketAvailabilities(new ArrayList<>());
		adminRoleRequestDto.setName(sanitizeRoleName((workspaceName + " " +  toTitleCase(permissionName))));
		adminRoleRequestDto.setNeedsAdditionalSelfRequestApproval(false);
		adminRoleRequestDto.setNeedsCustomScopes(false);
		adminRoleRequestDto.setNeedsOrgScopes(false);
		adminRoleRequestDto.setNotificationsActive(true);
		adminRoleRequestDto.setOrganizationAvailabilities(new ArrayList<>());
		adminRoleRequestDto.setRoleType("BUSINESS");
		adminRoleRequestDto.setSelfRequestable(true);
		adminRoleRequestDto.setWorkflowBased(true);
		adminRoleRequestDto.setWorkflowDefinition(workflow);
		return adminRoleRequestDto;
	}
	
	@Override
	public RoleDetailsVO callRoleCreate(String workspaceName, String permissionName, String creatorId) {
		CreateRoleRequestDto createRequestDto = this.prepareRoleCreateRequestDto(workspaceName,permissionName);
		RoleDetailsVO createRoleVO = new RoleDetailsVO();
		createRoleVO.setName(workspaceName + "_" +  permissionName);
		createRoleVO.setState(ConstantsUtility.PENDING_STATE);
		try {
			log.info("Calling identity management system to add role {} for workspace {} ", workspaceName + "_" + permissionName, workspaceName);
			CreateRoleResponseDto getResponse = identityClient.getRole(createRequestDto.getId());
			if(getResponse!=null && getResponse.getId()!=null) {
				createRoleVO.setId(getResponse.getId());
				createRoleVO.setLink(identityRoleUrl+workspaceName + "_" +  permissionName);
				createRoleVO.setState(ConstantsUtility.CREATED_STATE);
				log.info("Called identity management system to get role {} for workspace {} . Role fetched successfully with id {} ", workspaceName + "_" +  permissionName, workspaceName, getResponse.getId());
				return createRoleVO;
			}
			CreateRoleResponseDto createRoleResponseDto = identityClient.createRole(createRequestDto, creatorId);
			if(createRoleResponseDto!=null && createRoleResponseDto.getId()!=null) {
				createRoleVO.setId(createRoleResponseDto.getId());
				createRoleVO.setLink(identityRoleUrl+workspaceName + "_" +  permissionName);
				createRoleVO.setState(ConstantsUtility.CREATED_STATE);
				log.info("Called identity management system to add role {} for workspace {} . Role created successfully with id {} ", workspaceName + "_" +  permissionName, workspaceName, createRoleResponseDto.getId());
			}else {
				createRoleVO.setState(ConstantsUtility.FAILED_STATE);
				log.info("Called identity management system to add role {} for workspace {} . Role creat failed with unknown error", workspaceName + "_" +  permissionName, workspaceName);
			}
		}catch(Exception e) {
			createRoleVO.setState(ConstantsUtility.FAILED_STATE);
			log.error("Called identity management system to add role {} for workspace {} . Failed to create role with error {} ", workspaceName + "_" + permissionName, workspaceName, e.getMessage());
		}
		return createRoleVO;
	}
	
	public RoleDetailsVO updateRoleDetails(EntitlementDetailsVO roleEntitlementVO, RoleDetailsVO existingRoleVO, String workspaceName, String permissionName, String creatorId) {
		// Boolean isEntitlementsAssigned = false;
		// Boolean isCustomEntitlementAssigned = false;
		
		RoleDetailsVO updatedRole = new RoleDetailsVO();
		Boolean isRoleAvailable = false;
		if(existingRoleVO.getState()!=null) {
			if(!ConstantsUtility.CREATED_STATE.equalsIgnoreCase(existingRoleVO.getState())){
				RoleDetailsVO latestRole = this.callRoleCreate(workspaceName,permissionName,creatorId);
				if(ConstantsUtility.CREATED_STATE.equalsIgnoreCase(latestRole.getState())) {
					isRoleAvailable = true;
				}
				updatedRole = latestRole;
			}else {
				isRoleAvailable = true;
				updatedRole = existingRoleVO;
			}
		}
		if(isRoleAvailable) {
			//add entitlements
			List<EntitlementDetailsVO> adminEntitlementsVO = new ArrayList<>();
			adminEntitlementsVO.add(roleEntitlementVO);
			if(!ConstantsUtility.ASSIGNED_STATE.equalsIgnoreCase(updatedRole.getAssignEntitlementsState())) {
				HttpStatus assignAdminEntitlementStatus = identityClient.AssignEntitlementToRole(roleEntitlementVO.getEntitlementId(), updatedRole.getId());

				boolean adminEntitlementSuccess = (assignAdminEntitlementStatus.is2xxSuccessful() || (assignAdminEntitlementStatus.compareTo(HttpStatus.CONFLICT) == 0));

				if(adminEntitlementSuccess) {
					updatedRole.setAssignEntitlementsState(ConstantsUtility.ASSIGNED_STATE);
				}else {
					updatedRole.setAssignEntitlementsState(ConstantsUtility.INPROGRESS_STATE);
				}
			}
			//assign custom entitlement if any
			// if(customEntitlementName != null && !"".equalsIgnoreCase(customEntitlementName)){
			// 	if(!ConstantsUtility.ASSIGNED_STATE.equalsIgnoreCase(updatedRole.getAssignEntitlementsState())) {
			// 		EntiltlemetDetailsDto customEntitlementDetail = identityClient.getEntitlement(customEntitlementName);
			// 		if(customEntitlementDetail !=null && customEntitlementDetail.getUuid()!=null) {
			// 			HttpStatus assignAdminEntitlementStatus = identityClient.AssignEntitlementToRole(customEntitlementDetail.getEntitlementId(), updatedRole.getId());
			// 			if((assignAdminEntitlementStatus.is2xxSuccessful() || (assignAdminEntitlementStatus.compareTo(HttpStatus.CONFLICT) == 0))){
			// 				EntitlementDetailsVO customEntitlementVO = new EntitlementDetailsVO();
			// 				customEntitlementVO.setDisplayName(customEntitlementName);
			// 				customEntitlementVO.setEntitlementId(customEntitlementDetail.getEntitlementId());
			// 				customEntitlementVO.setState(ConstantsUtility.CREATED_STATE);
			// 				adminEntitlementsVO.add(customEntitlementVO);
			// 				isCustomEntitlementAssigned = true;
			// 				// updatedRole.setAssignEntitlementsState(ConstantsUtility.ASSIGNED_STATE);
			// 			}else {
			// 				updatedRole.setAssignEntitlementsState(ConstantsUtility.INPROGRESS_STATE);
			// 			}
			// 		}
			// 	}
			// }

			//setting all entitlements to role
			updatedRole.setEntitlements(adminEntitlementsVO);

			// Changing role assignment status 
			// if (customEntitlementName != null && !customEntitlementName.isEmpty()) {
			// 	if (isCustomEntitlementAssigned && isEntitlementsAssigned) {
			// 		updatedRole.setAssignEntitlementsState(ConstantsUtility.ASSIGNED_STATE);
			// 	}
			// } else {
			// 	if (isEntitlementsAssigned) {
			// 		updatedRole.setAssignEntitlementsState(ConstantsUtility.ASSIGNED_STATE);
			// 	}
			// }

			//assign Role Owner privileges
			if(updatedRole.getRoleOwner()==null || "".equalsIgnoreCase(updatedRole.getRoleOwner())) {
				HttpStatus assignRoleOwnerPrivileges = identityClient.AssignRoleOwnerPrivilegesToCreator(creatorId, updatedRole.getId());
				if(assignRoleOwnerPrivileges.is2xxSuccessful()) {
					updatedRole.setRoleOwner(creatorId);
				}
			}
			//assign Global Role Assigner privileges to creator and Tech user
			if(updatedRole.getRoleOwner()!=null && !"".equalsIgnoreCase(updatedRole.getRoleOwner()) 
					&& (updatedRole.getGlobalRoleAssigner()==null || "".equalsIgnoreCase(updatedRole.getGlobalRoleAssigner()))) {
				HttpStatus globalRoleAssignerPrivilegesStatus = identityClient.AssignGlobalRoleAssignerPrivilegesToCreator(creatorId, updatedRole.getId());
				if(globalRoleAssignerPrivilegesStatus.is2xxSuccessful()) {
					HttpStatus globalRoleAssignerPrivilegesStatusforTechUser = identityClient.AssignGlobalRoleAssignerPrivilegesToCreator(fabricTechUserId, updatedRole.getId());
					if(globalRoleAssignerPrivilegesStatusforTechUser.is2xxSuccessful()) {
						updatedRole.setGlobalRoleAssigner(creatorId);
					}
				}	
			}
			//assign Role Approver privileges
			if(updatedRole.getRoleOwner()!=null && !"".equalsIgnoreCase(updatedRole.getRoleOwner()) 
					&& (updatedRole.getGlobalRoleAssigner()!=null && !"".equalsIgnoreCase(updatedRole.getGlobalRoleAssigner()))
					&& (updatedRole.getRoleApprover()==null || "".equalsIgnoreCase(updatedRole.getRoleApprover()))) {
				HttpStatus roleApproverPrivilegesStatus = identityClient.AssignRoleApproverPrivilegesToCreator(creatorId, updatedRole.getId());
				if(roleApproverPrivilegesStatus.is2xxSuccessful()) {
					updatedRole.setRoleApprover(creatorId);
				}
			}

			// //assign secondary role approver if any
			// if(secondaryRoleApproverId !=null && !"".equalsIgnoreCase(secondaryRoleApproverId)){
			// 	HttpStatus secondaryRoleApproverPrivilegesStatus = identityClient.AssignRoleApproverPrivilegesToCreator(secondaryRoleApproverId, updatedRole.getId());
			// 	if(secondaryRoleApproverPrivilegesStatus.is2xxSuccessful()) {
			// 		updatedRole.setSecondaryRoleApprover(secondaryRoleApproverId);
			// 	}
			// }

		}else {
			log.info("Role {} creation and assignment still in progress for {} ", existingRoleVO.getName() ,  workspaceName);
			updatedRole.setAssignEntitlementsState(ConstantsUtility.INPROGRESS_STATE);
			updatedRole.setRoleOwner("");
			updatedRole.setGlobalRoleAssigner("");
			updatedRole.setRoleApprover("");
		}
		return updatedRole;
	}
	
	@Override
	public GroupDetailsVO callGroupAssign(GroupDetailsVO existingGroupDetailsVO, String workspaceId, String permissionName) {
		if(existingGroupDetailsVO!=null) {
			if(existingGroupDetailsVO.getState()!=null) {
				if(!ConstantsUtility.ASSIGNED_STATE.equalsIgnoreCase(existingGroupDetailsVO.getState())){
					String displayName = existingGroupDetailsVO.getGroupName();
					MicrosoftGroupDetailDto searchResult = fabricWorkspaceClient.searchGroup(displayName);
					if(searchResult!=null) {
						String groupIdentifier = searchResult.getId();
						if(searchResult.getId()!=null) {
							existingGroupDetailsVO.setGroupId(groupIdentifier);
							AddGroupDto addGroupDto = new AddGroupDto();
							addGroupDto.setDisplayName(displayName);
							addGroupDto.setIdentifier(groupIdentifier);
							addGroupDto.setPrincipalType("Group");
							addGroupDto.setGroupUserAccessRight(permissionName);
							GenericMessage addGroupResponse = fabricWorkspaceClient.addGroup(workspaceId,addGroupDto);
							if(addGroupResponse == null || !"SUCCESS".equalsIgnoreCase(addGroupResponse.getSuccess())) {
								log.error("Failed to add "+ displayName +" group to workspace {}", workspaceId);
								existingGroupDetailsVO.setState(ConstantsUtility.FAILED_STATE);
							}else {
								log.info("Successfully added "+ displayName +" Group to workspace {} ", workspaceId);
								existingGroupDetailsVO.setState(ConstantsUtility.ASSIGNED_STATE);
							}
						}
					}
				}
			}
		}
		return existingGroupDetailsVO;
	}
	
	@Override
	public FabricWorkspaceStatusVO fixBugsInWorkspaceUserManagement(FabricWorkspaceStatusVO currentStatus, String workspaceName, String creatorId, String workspaceId) {
		FabricWorkspaceStatusVO updatedVO = new FabricWorkspaceStatusVO();
		updatedVO = currentStatus;
		List<RoleDetailsVO> existingRoles = updatedVO.getRoles();
		List<RoleDetailsVO> updatedRoles = new ArrayList<>();
		for(RoleDetailsVO role : existingRoles) {
			RoleDetailsVO tempRole = role;
			String[] nameSplits = tempRole.getName().split(workspaceName+"_");
			tempRole.setLink(identityRoleUrl+workspaceName + "_" + nameSplits[1]);
			if(ConstantsUtility.PERMISSION_VIEWER.equalsIgnoreCase(nameSplits[1])) {
				Optional<EntitlementDetailsVO> existingViewerEntitlement = currentStatus.getEntitlements()!=null && !currentStatus.getEntitlements().isEmpty() ? 
						currentStatus.getEntitlements().stream().filter(n->(subgroupPrefix +  workspaceId + "_" + ConstantsUtility.PERMISSION_VIEWER).equalsIgnoreCase(n.getDisplayName())).findFirst() : null;
					EntitlementDetailsVO existingViewerEntitlementVO = null;
					if( existingViewerEntitlement!=null && existingViewerEntitlement.isPresent()) {
						existingViewerEntitlementVO = existingViewerEntitlement.get();
					}
				//remove contributor entitlement and add viewer entitlement
				List<EntitlementDetailsVO> roleEntitlementsVO = new ArrayList<>();
				roleEntitlementsVO.add(existingViewerEntitlementVO);
				tempRole.setEntitlements(roleEntitlementsVO);
				HttpStatus removeDnaEntitlementStatus = identityClient.removeEntitlementFromRole(subgroupPrefix +  workspaceId + "_" + ConstantsUtility.PERMISSION_CONTRIBUTOR, role.getId());
				HttpStatus assignDnaEntitlementStatus = identityClient.AssignEntitlementToRole(subgroupPrefix +  workspaceId + "_" + ConstantsUtility.PERMISSION_VIEWER, role.getId());
					if(assignDnaEntitlementStatus.is2xxSuccessful() || (assignDnaEntitlementStatus.compareTo(HttpStatus.CONFLICT) == 0)) {
						tempRole.setAssignEntitlementsState(ConstantsUtility.ASSIGNED_STATE);
					}else {
						tempRole.setAssignEntitlementsState(ConstantsUtility.INPROGRESS_STATE);
					}
				}
			updatedRoles.add(tempRole);
		}
		updatedVO.setRoles(updatedRoles);
		return updatedVO;
	}

	
	@Override
	public FabricWorkspaceStatusVO processWorkspaceUserManagement(FabricWorkspaceStatusVO currentStatus, String workspaceName, String creatorId, String workspaceId, String customGroupName, List<CustomGroupNameCollectionVO> customGroupNameCollection) {
				if(ConstantsUtility.INPROGRESS_STATE.equalsIgnoreCase(currentStatus.getState())) {
					boolean isAdminEntitlementAvailable = false;
					boolean isContributorEntitlementAvailable = false;
					boolean isMemberEntitlementAvailable = false;
					boolean isViewerEntitlementAvailable = false;
					EntitlementDetailsVO adminEntitlement = new EntitlementDetailsVO();
					EntitlementDetailsVO contributorEntitlement = new EntitlementDetailsVO();
					EntitlementDetailsVO memberEntitlement = new EntitlementDetailsVO();
					EntitlementDetailsVO viewerEntitlement = new EntitlementDetailsVO();
					
					RoleDetailsVO adminRole = new RoleDetailsVO();
					RoleDetailsVO contributorRole = new RoleDetailsVO();
					RoleDetailsVO memberRole = new RoleDetailsVO();
					RoleDetailsVO viewerRole = new RoleDetailsVO();
					
					List<EntitlementDetailsVO> entitlements  = currentStatus.getEntitlements();
					List<EntitlementDetailsVO> updatedEntitlements  = new ArrayList<>();
						//check for admin entitlement
						Optional<EntitlementDetailsVO> existingAdminEntitlement = entitlements!=null && !entitlements.isEmpty() ? 
								entitlements.stream().filter(n->(subgroupPrefix + workspaceId + "_" + ConstantsUtility.PERMISSION_ADMIN).equalsIgnoreCase(n.getDisplayName())).findFirst() : null;
							EntitlementDetailsVO existingAdminEntitlementVO = null;
							if( existingAdminEntitlement!=null && existingAdminEntitlement.isPresent()) {
								existingAdminEntitlementVO = existingAdminEntitlement.get();
							}else {
								existingAdminEntitlementVO = new EntitlementDetailsVO();
								existingAdminEntitlementVO.setState(ConstantsUtility.PENDING_STATE);
							}
							if(existingAdminEntitlementVO.getState()!=null) {
								if(!ConstantsUtility.CREATED_STATE.equalsIgnoreCase(existingAdminEntitlementVO.getState())){
									EntitlementDetailsVO latestAdminEntitlement = this.callEntitlementCreate(workspaceName,workspaceId,ConstantsUtility.PERMISSION_ADMIN);
									if(ConstantsUtility.CREATED_STATE.equalsIgnoreCase(latestAdminEntitlement.getState())) {
										isAdminEntitlementAvailable = true;
									}
									updatedEntitlements.add(latestAdminEntitlement);
									adminEntitlement = latestAdminEntitlement;
								}else {
									isAdminEntitlementAvailable = true;
									updatedEntitlements.add(existingAdminEntitlementVO);
									adminEntitlement = existingAdminEntitlementVO;
								}
							}
						//check for contributor entitlement
						Optional<EntitlementDetailsVO> existingContributorEntitlement = entitlements!=null && !entitlements.isEmpty() ? 
								entitlements.stream().filter(n->(subgroupPrefix +  workspaceId + "_" +  ConstantsUtility.PERMISSION_CONTRIBUTOR).equalsIgnoreCase(n.getDisplayName())).findFirst() : null;
							EntitlementDetailsVO existingContributorEntitlementVO = null;
							if( existingContributorEntitlement!=null && existingContributorEntitlement.isPresent()) {
								existingContributorEntitlementVO = existingContributorEntitlement.get();
							}else {
								existingContributorEntitlementVO = new EntitlementDetailsVO();
								existingContributorEntitlementVO.setState(ConstantsUtility.PENDING_STATE);
							}
							if(existingContributorEntitlementVO.getState()!=null) {
								if(!ConstantsUtility.CREATED_STATE.equalsIgnoreCase(existingContributorEntitlementVO.getState())){
									EntitlementDetailsVO latestContributorEntitlement = this.callEntitlementCreate(workspaceName,workspaceId,ConstantsUtility.PERMISSION_CONTRIBUTOR);
									if(ConstantsUtility.CREATED_STATE.equalsIgnoreCase(latestContributorEntitlement.getState())) {
										isContributorEntitlementAvailable = true;
									}
									updatedEntitlements.add(latestContributorEntitlement);
									contributorEntitlement = latestContributorEntitlement;
								}else {
									isContributorEntitlementAvailable = true;
									updatedEntitlements.add(existingContributorEntitlementVO);
									contributorEntitlement = existingContributorEntitlementVO;
								}
							}
						//check for Member entitlement
						Optional<EntitlementDetailsVO> existingMemberEntitlement = entitlements!=null && !entitlements.isEmpty() ? 
								entitlements.stream().filter(n->(subgroupPrefix + workspaceId + "_" + ConstantsUtility.PERMISSION_MEMBER).equalsIgnoreCase(n.getDisplayName())).findFirst() : null;
							EntitlementDetailsVO existingMemberEntitlementVO = null;
							if( existingMemberEntitlement!=null && existingMemberEntitlement.isPresent()) {
								existingMemberEntitlementVO = existingMemberEntitlement.get();
							}else {
								existingMemberEntitlementVO = new EntitlementDetailsVO();
								existingMemberEntitlementVO.setState(ConstantsUtility.PENDING_STATE);
							}
							if(existingMemberEntitlementVO.getState()!=null) {
								if(!ConstantsUtility.CREATED_STATE.equalsIgnoreCase(existingMemberEntitlementVO.getState())){
									EntitlementDetailsVO latestMemberEntitlement = this.callEntitlementCreate(workspaceName,workspaceId,ConstantsUtility.PERMISSION_MEMBER);
									if(ConstantsUtility.CREATED_STATE.equalsIgnoreCase(latestMemberEntitlement.getState())) {
										isMemberEntitlementAvailable = true;
									}
									updatedEntitlements.add(latestMemberEntitlement);
									memberEntitlement = latestMemberEntitlement;
								}else {
									isMemberEntitlementAvailable = true;
									updatedEntitlements.add(existingMemberEntitlementVO);
									memberEntitlement = existingMemberEntitlementVO;
								}
							}
						//check for viewer entitlement
						Optional<EntitlementDetailsVO> existingViewerEntitlement = entitlements!=null && !entitlements.isEmpty() ? 
								entitlements.stream().filter(n->(subgroupPrefix +  workspaceId + "_" + ConstantsUtility.PERMISSION_VIEWER).equalsIgnoreCase(n.getDisplayName())).findFirst() : null;
							EntitlementDetailsVO existingViewerEntitlementVO = null;
							if( existingViewerEntitlement!=null && existingViewerEntitlement.isPresent()) {
								existingViewerEntitlementVO = existingViewerEntitlement.get();
							}else {
								existingViewerEntitlementVO = new EntitlementDetailsVO();
								existingViewerEntitlementVO.setState(ConstantsUtility.PENDING_STATE);
							}
							if(existingViewerEntitlementVO.getState()!=null) {
								if(!ConstantsUtility.CREATED_STATE.equalsIgnoreCase(existingViewerEntitlementVO.getState())){
									EntitlementDetailsVO latestViewerEntitlement = this.callEntitlementCreate(workspaceName,workspaceId,ConstantsUtility.PERMISSION_VIEWER);
									if(ConstantsUtility.CREATED_STATE.equalsIgnoreCase(latestViewerEntitlement.getState())) {
										isViewerEntitlementAvailable = true;
									}
									updatedEntitlements.add(latestViewerEntitlement);
									viewerEntitlement = latestViewerEntitlement;
								}else {
									isViewerEntitlementAvailable = true;
									updatedEntitlements.add(existingViewerEntitlementVO);
									viewerEntitlement = existingViewerEntitlementVO;
								}
							}
					currentStatus.setEntitlements(updatedEntitlements);
					
					List<RoleDetailsVO> roles  = currentStatus.getRoles();
					List<RoleDetailsVO> updatedRoles  = new ArrayList<>();
						//check for admin Role
						Optional<RoleDetailsVO> existingAdminRole = roles!=null && !roles.isEmpty() ? roles.stream().filter(n->(workspaceName + "_" + ConstantsUtility.PERMISSION_ADMIN).equalsIgnoreCase(n.getName())).findFirst() : null;
							RoleDetailsVO existingAdminRoleVO = null;
							if(existingAdminRole!=null && existingAdminRole.isPresent()) {
								existingAdminRoleVO = existingAdminRole.get();
							}else {
								existingAdminRoleVO = new RoleDetailsVO();
								existingAdminRoleVO.setState(ConstantsUtility.PENDING_STATE);
								existingAdminRoleVO.setLink(identityRoleUrl+workspaceName + "_" + ConstantsUtility.PERMISSION_ADMIN);
							}
							RoleDetailsVO updatedAdminRoleVO = this.updateRoleDetails(adminEntitlement, existingAdminRoleVO, workspaceName, ConstantsUtility.PERMISSION_ADMIN, creatorId);
							adminRole = updatedAdminRoleVO;
							updatedRoles.add(adminRole);
						//check for contributor Role
						Optional<RoleDetailsVO> existingContributorRole = roles!=null && !roles.isEmpty() ? roles.stream().filter(n->(workspaceName + "_" + ConstantsUtility.PERMISSION_CONTRIBUTOR).equalsIgnoreCase(n.getName())).findFirst() : null;
							RoleDetailsVO existingContributorRoleVO = null;
							if(existingContributorRole!=null && existingContributorRole.isPresent()) {
								existingContributorRoleVO = existingContributorRole.get();
							}else {
								existingContributorRoleVO = new RoleDetailsVO();
								existingContributorRoleVO.setState(ConstantsUtility.PENDING_STATE);
								existingContributorRoleVO.setLink(identityRoleUrl+workspaceName + "_" + ConstantsUtility.PERMISSION_CONTRIBUTOR);
							}
							RoleDetailsVO updatedContributorRoleVO = this.updateRoleDetails(contributorEntitlement, existingContributorRoleVO, workspaceName, ConstantsUtility.PERMISSION_CONTRIBUTOR, creatorId);
							contributorRole = updatedContributorRoleVO;
							updatedRoles.add(contributorRole);
						//check for member Role
						Optional<RoleDetailsVO> existingMemberRole = roles!=null && !roles.isEmpty() ? roles.stream().filter(n->(workspaceName + "_" + ConstantsUtility.PERMISSION_MEMBER).equalsIgnoreCase(n.getName())).findFirst() : null;
							RoleDetailsVO existingMemberRoleVO = null;
							if(existingMemberRole!=null && existingMemberRole.isPresent()) {
								existingMemberRoleVO = existingMemberRole.get();
							}else {
								existingMemberRoleVO = new RoleDetailsVO();
								existingMemberRoleVO.setState(ConstantsUtility.PENDING_STATE);
								existingMemberRoleVO.setLink(identityRoleUrl+workspaceName + "_" + ConstantsUtility.PERMISSION_MEMBER);
							}
							RoleDetailsVO updatedMemberRoleVO = this.updateRoleDetails(memberEntitlement, existingMemberRoleVO, workspaceName, ConstantsUtility.PERMISSION_MEMBER, creatorId);
							memberRole = updatedMemberRoleVO;
							updatedRoles.add(memberRole);
						//check for viewer Role
						Optional<RoleDetailsVO> existingViewerRole = roles!=null && !roles.isEmpty() ? roles.stream().filter(n->(workspaceName + "_" + ConstantsUtility.PERMISSION_VIEWER).equalsIgnoreCase(n.getName())).findFirst() : null;
							RoleDetailsVO existingViewerRoleVO = null;
							if(existingViewerRole!=null && existingViewerRole.isPresent()) {
								existingViewerRoleVO = existingViewerRole.get();
							}else {
								existingViewerRoleVO = new RoleDetailsVO();
								existingViewerRoleVO.setState(ConstantsUtility.PENDING_STATE);
								existingViewerRoleVO.setLink(identityRoleUrl+workspaceName + "_" + ConstantsUtility.PERMISSION_VIEWER);
							}
							RoleDetailsVO updatedViewerRoleVO = this.updateRoleDetails(viewerEntitlement, existingViewerRoleVO, workspaceName, ConstantsUtility.PERMISSION_VIEWER, creatorId);
							viewerRole = updatedViewerRoleVO;
							updatedRoles.add(viewerRole);
					currentStatus.setRoles(updatedRoles);
					
					//adding group details
					List<GroupDetailsVO> groups  = currentStatus.getMicrosoftGroups();
					List<GroupDetailsVO> updatedMicrosoftFabricGroups = new ArrayList<>();
					List<String> availableGroupNames = new ArrayList<>();
					boolean isAdminGroupAssigned = false;
					GroupDetailsVO adminGroupVO = new GroupDetailsVO();
					boolean isContributorGroupAssigned = false;
					GroupDetailsVO contributorGroupVO = new GroupDetailsVO();
					boolean isMemberGroupAssigned = false;
					GroupDetailsVO memberGroupVO = new GroupDetailsVO();
					boolean isViewerGroupAssigned = false;
					GroupDetailsVO viewerGroupVO = new GroupDetailsVO();
					boolean isCustomGroupAssigned = false;
					GroupDetailsVO customGroupVO = new GroupDetailsVO();
					List<GroupDetailsVO> customGroupVOList = new ArrayList<>();
					GroupDetailsVO customGroup = new GroupDetailsVO();

					boolean isAdminGroupAvailable = false;
					boolean isContributorGroupAvailable = false;
					boolean isMemberGroupAvailable = false;
					boolean isViewerGroupAvailable = false;
					boolean isCustomGroupAvailable = false;
					//checks if groups are available
					if(groups!=null && !groups.isEmpty()) {
						for(GroupDetailsVO tempGrp : groups) {
							if(tempGrp.getGroupName()!=  null){
								if(tempGrp.getGroupName().contains(ConstantsUtility.PERMISSION_ADMIN) && tempGrp.getGroupName().contains(dnaGroupPrefix) && tempGrp.getGroupName().contains(workspaceId)) {
									adminGroupVO = tempGrp;
									isAdminGroupAvailable = true;
								}
								if(tempGrp.getGroupName().contains(ConstantsUtility.PERMISSION_CONTRIBUTOR) && tempGrp.getGroupName().contains(dnaGroupPrefix) && tempGrp.getGroupName().contains(workspaceId)) {
									contributorGroupVO = tempGrp;
									isContributorGroupAvailable = true;
								}
								if(tempGrp.getGroupName().contains(ConstantsUtility.PERMISSION_MEMBER) && tempGrp.getGroupName().contains(dnaGroupPrefix) && tempGrp.getGroupName().contains(workspaceId)) {
									memberGroupVO = tempGrp;
									isMemberGroupAvailable = true;
								}
								if(tempGrp.getGroupName().contains(ConstantsUtility.PERMISSION_VIEWER) && tempGrp.getGroupName().contains(dnaGroupPrefix) && tempGrp.getGroupName().contains(workspaceId)) {
									viewerGroupVO = tempGrp;
									isViewerGroupAvailable = true;
								}
								if(customGroupName != null && !"".equalsIgnoreCase(customGroupName)){
									if(customGroupName.equalsIgnoreCase(tempGrp.getGroupName())) {
										customGroupVO = tempGrp;
										isCustomGroupAvailable = true;
									}
								}
								if(customGroupNameCollection != null && !customGroupNameCollection.isEmpty()){
									for(CustomGroupNameCollectionVO customGroupCollectionElement:customGroupNameCollection)	{
										String groupName = customGroupCollectionElement.getGroupName();
										if(groupName != null && !groupName.trim().isEmpty()) {
											if (tempGrp.getGroupName().equalsIgnoreCase(customGroupCollectionElement.getGroupName())) {
												if(!customGroupVOList.contains(tempGrp)) {
													customGroupVOList.add(tempGrp);	
													log.info("Added matched group to customGroupVOList: {}", tempGrp.getGroupName());
												} else {
													log.info("Group {} already exists in customGroupVOList, not adding.", tempGrp.getGroupName());
												}	
											}
										}
									}
								}
							}
						}
					}
					if(!isAdminGroupAvailable) {
						adminGroupVO = new GroupDetailsVO();
						adminGroupVO.setState(ConstantsUtility.PENDING_STATE);
						adminGroupVO.setGroupName(dnaGroupPrefix+workspaceId+ "_"+ ConstantsUtility.PERMISSION_ADMIN);
					}
					if(!isContributorGroupAvailable) {
						contributorGroupVO = new GroupDetailsVO();
						contributorGroupVO.setState(ConstantsUtility.PENDING_STATE);
						contributorGroupVO.setGroupName(dnaGroupPrefix+workspaceId+ "_"+ ConstantsUtility.PERMISSION_CONTRIBUTOR);
					}
					if(!isMemberGroupAvailable) {
						memberGroupVO = new GroupDetailsVO();
						memberGroupVO.setState(ConstantsUtility.PENDING_STATE);
						memberGroupVO.setGroupName(dnaGroupPrefix+workspaceId+ "_"+ ConstantsUtility.PERMISSION_MEMBER);
					}
					if(!isViewerGroupAvailable) {
						viewerGroupVO = new GroupDetailsVO();
						viewerGroupVO.setState(ConstantsUtility.PENDING_STATE);
						viewerGroupVO.setGroupName(dnaGroupPrefix+workspaceId+ "_"+ ConstantsUtility.PERMISSION_VIEWER);
					}
					if(customGroupName!=null && !"".equalsIgnoreCase(customGroupName)){
						if(!isCustomGroupAvailable) {
							customGroupVO = new GroupDetailsVO();
							customGroupVO.setState(ConstantsUtility.PENDING_STATE);
							customGroupVO.setGroupName(customGroupName);
						}
					}
					if(customGroupNameCollection!=null && !customGroupNameCollection.isEmpty()){
							for (CustomGroupNameCollectionVO customGroupElemnt : customGroupNameCollection) {
								String groupName = customGroupElemnt.getGroupName();
								if(groupName != null && !groupName.trim().isEmpty()) {
									boolean isGroupInList = customGroupVOList.stream()
											.anyMatch(g -> g.getGroupName().equalsIgnoreCase(groupName));
									if(!isGroupInList){
										GroupDetailsVO newGroup = new GroupDetailsVO();
										newGroup.setGroupName(groupName);
										newGroup.setState(ConstantsUtility.PENDING_STATE);
										customGroupVOList.add(newGroup); 
										log.info("Added new custom group to the list: {}", newGroup.getGroupName());
									} else {
										log.info("Custom group {} already exists in the list, not adding.", groupName);
									}
								}
							}
							log.info("Total {} Number of Custom groups to be processed from collection: {}", customGroupVOList.size(), customGroupVOList);
						
					}
					//check if groups are assigned
					FabricGroupsCollectionDto usersGroupsCollection =	fabricWorkspaceClient.getGroupUsersInfo(workspaceId);
					//change status if available and also assigned, if not create and assign
					if(usersGroupsCollection!=null && usersGroupsCollection.getValue()!=null && !usersGroupsCollection.getValue().isEmpty()) {
						for(AddGroupDto userGroupDetail : usersGroupsCollection.getValue()) {
							if(userGroupDetail!=null && !ConstantsUtility.GROUPPRINCIPAL_APP_TYPE.equalsIgnoreCase(userGroupDetail.getPrincipalType())) {
								if(userGroupDetail.getDisplayName().equalsIgnoreCase(adminGroupVO.getGroupName())) {
									isAdminGroupAssigned = true;
									adminGroupVO.setState(ConstantsUtility.ASSIGNED_STATE);
									adminGroupVO.setGroupId(userGroupDetail.getIdentifier());
								}
								if(userGroupDetail.getDisplayName().equalsIgnoreCase(contributorGroupVO.getGroupName())) {
									isContributorGroupAssigned = true;
									contributorGroupVO.setState(ConstantsUtility.ASSIGNED_STATE);
									contributorGroupVO.setGroupId(userGroupDetail.getIdentifier());
								}
								if(userGroupDetail.getDisplayName().equalsIgnoreCase(memberGroupVO.getGroupName())) {
									isMemberGroupAssigned = true;
									memberGroupVO.setState(ConstantsUtility.ASSIGNED_STATE);
									memberGroupVO.setGroupId(userGroupDetail.getIdentifier());
								}
								if(userGroupDetail.getDisplayName().equalsIgnoreCase(viewerGroupVO.getGroupName())) {
									isViewerGroupAssigned = true;
									viewerGroupVO.setState(ConstantsUtility.ASSIGNED_STATE);
									viewerGroupVO.setGroupId(userGroupDetail.getIdentifier());
								}
								if(customGroupName!=null && !"".equalsIgnoreCase(customGroupName)){
									if(userGroupDetail.getDisplayName().equalsIgnoreCase(customGroupVO.getGroupName())) {
										isCustomGroupAssigned = true;
										customGroupVO.setState(ConstantsUtility.ASSIGNED_STATE);
										customGroupVO.setGroupId(userGroupDetail.getIdentifier());
									}
								}
							}
						}
						if(customGroupNameCollection!=null && !customGroupNameCollection.isEmpty()){
								for (GroupDetailsVO customGroupEle : customGroupVOList) {
										AddGroupDto matchedGroup = usersGroupsCollection.getValue().stream()
												.filter(g -> g.getDisplayName().equalsIgnoreCase(customGroupEle.getGroupName()))
												.findFirst()
												.orElse(null);

										if (matchedGroup != null) {
											customGroupEle.setState(ConstantsUtility.ASSIGNED_STATE);
											customGroupEle.setGroupId(matchedGroup.getIdentifier());
											log.info("Custom group {} is already assigned", customGroupEle.getGroupName());
										} else {
											customGroupEle.setState(ConstantsUtility.PENDING_STATE);
										}
									}
							}
					}
					if(!isAdminGroupAssigned) {
						adminGroupVO = this.callGroupAssign(adminGroupVO, workspaceId, ConstantsUtility.PERMISSION_ADMIN);
					}
					if(!isContributorGroupAssigned) {
						contributorGroupVO = this.callGroupAssign(contributorGroupVO, workspaceId, ConstantsUtility.PERMISSION_CONTRIBUTOR);
					}
					if(!isMemberGroupAssigned) {
						memberGroupVO = this.callGroupAssign(memberGroupVO, workspaceId, ConstantsUtility.PERMISSION_MEMBER);
					}
					if(!isViewerGroupAssigned) {
						viewerGroupVO = this.callGroupAssign(viewerGroupVO, workspaceId, ConstantsUtility.PERMISSION_VIEWER);
					}
					if(customGroupName!=null && !"".equalsIgnoreCase(customGroupName)){
						if(!isCustomGroupAssigned) {
							customGroupVO = this.callGroupAssign(customGroupVO, workspaceId, ConstantsUtility.PERMISSION_ADMIN);
						}
					}
					if(customGroupNameCollection!= null && !customGroupNameCollection.isEmpty()){
							for(GroupDetailsVO customGroupList: customGroupVOList){
								if(customGroupList.getState()!=null){
									if(ConstantsUtility.PENDING_STATE.equalsIgnoreCase(customGroupList.getState())){
										 String roleName = customGroupNameCollection.stream()
												.filter(g -> g.getGroupName() != null &&
															g.getGroupName().equalsIgnoreCase(customGroupList.getGroupName()))
												.map(CustomGroupNameCollectionVO::getRoleName)
												.findFirst()
												.orElse(null);
										customGroup = this.callGroupAssign(customGroupList, workspaceId, roleName);
									}
							}
						}	
				}

					updatedMicrosoftFabricGroups.add(adminGroupVO);
					updatedMicrosoftFabricGroups.add(contributorGroupVO);
					updatedMicrosoftFabricGroups.add(memberGroupVO);
					updatedMicrosoftFabricGroups.add(viewerGroupVO);

					if(customGroupName!=null && !"".equalsIgnoreCase(customGroupName)){
						updatedMicrosoftFabricGroups.add(customGroupVO);
					}

					if(customGroupNameCollection!=null && !customGroupNameCollection.isEmpty()){
						 for (GroupDetailsVO customGroupList  : customGroupVOList) {
        					if (customGroupList != null && customGroupList.getGroupName() != null && 
            					!customGroupList.getGroupName().trim().isEmpty()) {
									if(updatedMicrosoftFabricGroups.stream().noneMatch(g -> g.getGroupName().equalsIgnoreCase(customGroupList.getGroupName()))) {
										log.info("Adding custom group {} to updated Microsoft Fabric Groups", customGroupList.getGroupName());
            							updatedMicrosoftFabricGroups.add(customGroupList);
								}
        					}
    					}
					}				
					 
					currentStatus.setMicrosoftGroups(updatedMicrosoftFabricGroups);
					
					if(adminEntitlement.getState().equalsIgnoreCase(ConstantsUtility.CREATED_STATE) && 
							contributorEntitlement.getState().equalsIgnoreCase(ConstantsUtility.CREATED_STATE) && 
							memberEntitlement.getState().equalsIgnoreCase(ConstantsUtility.CREATED_STATE) && 
							viewerEntitlement.getState().equalsIgnoreCase(ConstantsUtility.CREATED_STATE) && 
							
							ConstantsUtility.ASSIGNED_STATE.equalsIgnoreCase(adminRole.getAssignEntitlementsState()) &&
							ConstantsUtility.ASSIGNED_STATE.equalsIgnoreCase(contributorRole.getAssignEntitlementsState()) &&
							ConstantsUtility.ASSIGNED_STATE.equalsIgnoreCase(memberRole.getAssignEntitlementsState()) &&
							ConstantsUtility.ASSIGNED_STATE.equalsIgnoreCase(viewerRole.getAssignEntitlementsState()) && 
							
							ConstantsUtility.ASSIGNED_STATE.equalsIgnoreCase(adminGroupVO.getState()) && 
							ConstantsUtility.ASSIGNED_STATE.equalsIgnoreCase(contributorGroupVO.getState()) && 
							ConstantsUtility.ASSIGNED_STATE.equalsIgnoreCase(memberGroupVO.getState()) && 
							ConstantsUtility.ASSIGNED_STATE.equalsIgnoreCase(viewerGroupVO.getState()) ) {
								
								if(customGroupName != null && !"".equalsIgnoreCase(customGroupName)){
									if(ConstantsUtility.ASSIGNED_STATE.equalsIgnoreCase(customGroupVO.getState())){
										currentStatus.setState(ConstantsUtility.COMPLETED_STATE);
									}
								}else{
									currentStatus.setState(ConstantsUtility.COMPLETED_STATE);
								}
								if(customGroupNameCollection != null && !customGroupNameCollection.isEmpty()){
									for(GroupDetailsVO customGroupElement : customGroupVOList){
										if(ConstantsUtility.ASSIGNED_STATE.equalsIgnoreCase(customGroupElement.getState())){
										currentStatus.setState(ConstantsUtility.COMPLETED_STATE);
										}
										else {
											currentStatus.setState(ConstantsUtility.COMPLETED_STATE);
										}
									}
								}	
					}
				}
				return currentStatus;
	}

	 
	@Override 
	public List<GroupDetailsVO> autoProcessGroupsUsers(List<GroupDetailsVO> existingGroupsDetails, String workspaceName, String creatorId, String workspaceId, String customGroupName, List<CustomGroupNameCollectionVO> customGroupNameCollection, String division) {
		List<GroupDetailsVO>  updatedGroups = new ArrayList<>();
		boolean isAdminGroupAvailable = false;
		GroupDetailsVO adminGroupVO = new GroupDetailsVO();
		boolean isContributorGroupAvailable = false;
		GroupDetailsVO contributorGroupVO = new GroupDetailsVO();
		boolean isMemberGroupAvailable = false;
		GroupDetailsVO memberGroupVO = new GroupDetailsVO();
		boolean isViewerGroupAvailable = false;
		GroupDetailsVO viewerGroupVO = new GroupDetailsVO();
		boolean isDefaultGroupAvailable = false;
		GroupDetailsVO customGroupVO = new GroupDetailsVO();
		boolean isCustomGroupAvailable = false;
		List<GroupDetailsVO> customGroupVOList = new ArrayList<>();
		List<GroupDetailsVO> missingCustomGroupVOList = new ArrayList<>();
		GroupDetailsVO customGroup = new GroupDetailsVO();
		for(GroupDetailsVO tempGrp : existingGroupsDetails) {
			if(tempGrp.getGroupName()!=  null){
				if(tempGrp.getGroupName().contains(ConstantsUtility.PERMISSION_ADMIN) && tempGrp.getGroupName().contains(dnaGroupPrefix) && tempGrp.getGroupName().contains(workspaceId)) {
					adminGroupVO = tempGrp;
				}
				if(tempGrp.getGroupName().contains(ConstantsUtility.PERMISSION_CONTRIBUTOR) && tempGrp.getGroupName().contains(dnaGroupPrefix) && tempGrp.getGroupName().contains(workspaceId)) {
					contributorGroupVO = tempGrp;
				}
				if(tempGrp.getGroupName().contains(ConstantsUtility.PERMISSION_MEMBER) && tempGrp.getGroupName().contains(dnaGroupPrefix) && tempGrp.getGroupName().contains(workspaceId)) {
					memberGroupVO = tempGrp;
				}
				if(tempGrp.getGroupName().contains(ConstantsUtility.PERMISSION_VIEWER) && tempGrp.getGroupName().contains(dnaGroupPrefix) && tempGrp.getGroupName().contains(workspaceId)) {
					viewerGroupVO = tempGrp;
				}
				if(customGroupName !=null && !"".equalsIgnoreCase(customGroupName)){
					if(customGroupName.equalsIgnoreCase(tempGrp.getGroupName())) {
						customGroupVO = tempGrp;
					}
				}
				if(customGroupNameCollection!=null && !customGroupNameCollection.isEmpty()){
					for (CustomGroupNameCollectionVO customGroupCollectionElement : customGroupNameCollection) {
						String groupName = customGroupCollectionElement.getGroupName();
						if (groupName != null && !groupName.trim().isEmpty()) {
							if (tempGrp.getGroupName().equalsIgnoreCase(groupName)) {
								if(customGroupVOList.stream().noneMatch(g -> g.getGroupName().equalsIgnoreCase(tempGrp.getGroupName()))) {
								   customGroupVOList.add(tempGrp);
								}
							}
						}
					}
				}
			}

		}
		//check for all groups and users for cleanup
		FabricGroupsCollectionDto	usersGroupsCollection =	fabricWorkspaceClient.getGroupUsersInfo(workspaceId);
		if(usersGroupsCollection!=null && usersGroupsCollection.getValue()!=null && !usersGroupsCollection.getValue().isEmpty()) {
			for(AddGroupDto userGroupDetail : usersGroupsCollection.getValue()) {
				if(userGroupDetail!=null && !ConstantsUtility.GROUPPRINCIPAL_APP_TYPE.equalsIgnoreCase(userGroupDetail.getPrincipalType())) {
					if(ConstantsUtility.GROUPPRINCIPAL_USER_TYPE.equalsIgnoreCase(userGroupDetail.getPrincipalType())) {
						if(!userGroupDetail.getIdentifier().toLowerCase().contains(creatorId.toLowerCase()+"@")
						&& Arrays.stream(userRemovalIgnorePatterns).noneMatch(pattern -> userGroupDetail.getIdentifier().toLowerCase().contains(pattern.toLowerCase()))) {
							// fabricWorkspaceClient.removeUserGroup(workspaceId, userGroupDetail.getIdentifier());
						}
					}
					else if(ConstantsUtility.GROUPPRINCIPAL_GROUP_TYPE.equalsIgnoreCase(userGroupDetail.getPrincipalType())) {
						if((onboardGroupDisplayName).equalsIgnoreCase(userGroupDetail.getDisplayName())) {
							isDefaultGroupAvailable = true;
						}
						else if(userGroupDetail.getDisplayName().equalsIgnoreCase(adminGroupVO.getGroupName())) {
							isAdminGroupAvailable = true;
							adminGroupVO.setState(ConstantsUtility.ASSIGNED_STATE);
							adminGroupVO.setGroupId(userGroupDetail.getIdentifier());
						}
						else if(userGroupDetail.getDisplayName().equalsIgnoreCase(contributorGroupVO.getGroupName())) {
							isContributorGroupAvailable = true;
							contributorGroupVO.setState(ConstantsUtility.ASSIGNED_STATE);
							contributorGroupVO.setGroupId(userGroupDetail.getIdentifier());
						}
						else if(userGroupDetail.getDisplayName().equalsIgnoreCase(memberGroupVO.getGroupName())) {
							isMemberGroupAvailable = true;
							memberGroupVO.setState(ConstantsUtility.ASSIGNED_STATE);
							memberGroupVO.setGroupId(userGroupDetail.getIdentifier());
						}
						else if(userGroupDetail.getDisplayName().equalsIgnoreCase(viewerGroupVO.getGroupName())) {
							isViewerGroupAvailable = true;
							viewerGroupVO.setState(ConstantsUtility.ASSIGNED_STATE);
							viewerGroupVO.setGroupId(userGroupDetail.getIdentifier());
						}
						else if (customGroupVO != null && customGroupName != null && !"".equalsIgnoreCase(customGroupName)){ 
							if(userGroupDetail.getDisplayName().equalsIgnoreCase(customGroupVO.getGroupName())){
								isCustomGroupAvailable = true;
								customGroupVO.setState(ConstantsUtility.ASSIGNED_STATE);
								customGroupVO.setGroupId(userGroupDetail.getIdentifier());
							}
						}
						else {
							//fabricWorkspaceClient.removeUserGroup(workspaceId, userGroupDetail.getDisplayName());
							log.info("Custom group {} assigned to workspace {} , ignoring.", userGroupDetail.getDisplayName(), workspaceId);
						}
					}
				}
			}
			//process custom group collection
			if(customGroupVOList !=null && !customGroupVOList.isEmpty() &&!customGroupNameCollection.isEmpty()){	
				for(GroupDetailsVO customgroupList:customGroupVOList){
					boolean isMatched = false;
					for(AddGroupDto userGroupDetail : usersGroupsCollection.getValue()) {
						if(userGroupDetail!=null && !ConstantsUtility.GROUPPRINCIPAL_APP_TYPE.equalsIgnoreCase(userGroupDetail.getPrincipalType()) && 
							ConstantsUtility.GROUPPRINCIPAL_GROUP_TYPE.equalsIgnoreCase(userGroupDetail.getPrincipalType())) {
								if(userGroupDetail.getDisplayName().equalsIgnoreCase( customgroupList.getGroupName())){
									customgroupList.setState(ConstantsUtility.ASSIGNED_STATE);
									customgroupList.setGroupId(userGroupDetail.getIdentifier());
									isMatched = true;
									break; // Exit the inner loop if a match is found
								}
							}
						}
						if(!isMatched){
							log.info("userGroupDetail did not match with custom group from collection {} adding it to MissingVo to Autoprocess", customgroupList.getGroupName());
							if (!missingCustomGroupVOList.contains(customgroupList)) {
								missingCustomGroupVOList.add(customgroupList);
							}
						}
				}
				log.info("Total missingGroupVO to be auto Processed are", missingCustomGroupVOList);	
			}
		}										
		if(!isDefaultGroupAvailable && division != null && "fc".equalsIgnoreCase(division)) {
			AddGroupDto addGroupDto = new AddGroupDto();
			addGroupDto.setDisplayName(onboardGroupDisplayName);
			addGroupDto.setIdentifier(onboardGroupIdenitifier);
			addGroupDto.setPrincipalType("Group");
			addGroupDto.setGroupUserAccessRight("Admin");
			GenericMessage addGroupResponse = fabricWorkspaceClient.addGroup(workspaceId,addGroupDto);
			if(addGroupResponse == null || !"SUCCESS".equalsIgnoreCase(addGroupResponse.getSuccess())) {
				log.error("Failed to add default group to workspace {}", workspaceId);
				MessageDescription message = new MessageDescription();
				message.setMessage("Failed to add default group to created workspace " + workspaceId + ". Please add Default Group to your workspace manually or contact Admin.");
			}else {
				log.info("Successfully added  default Group to workspace {} ", workspaceId);
			}
		}
		if(isAdminGroupAvailable) {
			updatedGroups.add(adminGroupVO);
		}else {
			log.info("Admin group is missing for workspace {} after provisioning, trying to reassign",workspaceId);
			adminGroupVO = this.callGroupAssign(adminGroupVO, workspaceId, ConstantsUtility.PERMISSION_ADMIN);
			updatedGroups.add(adminGroupVO);
		}
		if(isContributorGroupAvailable) {
			updatedGroups.add(contributorGroupVO);
		}else {
			log.info("Contributor group is missing for workspace {} after provisioning, trying to reassign",workspaceId);
			contributorGroupVO = this.callGroupAssign(contributorGroupVO, workspaceId, ConstantsUtility.PERMISSION_CONTRIBUTOR);
			updatedGroups.add(contributorGroupVO);
		}
		if(isMemberGroupAvailable) {
			updatedGroups.add(memberGroupVO);
		}else {
			log.info("Member group is missing for workspace {} after provisioning, trying to reassign",workspaceId);
			memberGroupVO = this.callGroupAssign(memberGroupVO, workspaceId, ConstantsUtility.PERMISSION_MEMBER);
			updatedGroups.add(memberGroupVO);
		}
		if(isViewerGroupAvailable) {
			updatedGroups.add(viewerGroupVO);
		}else {
			log.info("Viewer group is missing for workspace {} after provisioning, trying to reassign",workspaceId);
			viewerGroupVO = this.callGroupAssign(viewerGroupVO, workspaceId, ConstantsUtility.PERMISSION_VIEWER);
			updatedGroups.add(viewerGroupVO);
		}
		if(customGroupName !=null && !"".equalsIgnoreCase(customGroupName)){ 
			if(isCustomGroupAvailable) {
				updatedGroups.add(customGroupVO);
			}else {
				log.info("Custom group is missing for workspace {} after provisioning, trying to reassign",workspaceId);
				customGroupVO = this.callGroupAssign(customGroupVO, workspaceId, ConstantsUtility.PERMISSION_ADMIN);
				updatedGroups.add(customGroupVO);
			}
		}
		if(customGroupNameCollection !=null && !customGroupNameCollection.isEmpty()){
			for(GroupDetailsVO customGroupElement: customGroupVOList){
				if(missingCustomGroupVOList.contains(customGroupElement)){
					customGroupElement.setState(ConstantsUtility.PENDING_STATE);
					String roleName = customGroupNameCollection.stream()
							.filter(g -> g.getGroupName() != null &&
										g.getGroupName().equalsIgnoreCase(customGroupElement.getGroupName()))
							.map(CustomGroupNameCollectionVO::getRoleName)
							.findFirst()
							.orElse(null);
					GroupDetailsVO updatedGroup = this.callGroupAssign(customGroupElement, workspaceId, roleName);
					updatedGroups.add(updatedGroup);
				} else{
					updatedGroups.add(customGroupElement);
				}	
			}
		}
		return updatedGroups;
	}
	
	@Override
	@Transactional
	public GenericMessage delete(String id, boolean skipDeleteFabricWorkspace) {
		FabricWorkspaceVO existingWorkspace = this.getById(id);
		GenericMessage responseMessage = new GenericMessage();
		List<MessageDescription> errors = new ArrayList<>();
		List<MessageDescription> warnings = new ArrayList<>();
		try {
			if(!skipDeleteFabricWorkspace) {
				ErrorResponseDto deleteResponse = fabricWorkspaceClient.deleteWorkspace(id);
				if(deleteResponse!=null && deleteResponse.getMessage() != null) {
						MessageDescription message = new MessageDescription();
						message.setMessage(deleteResponse.getMessage());
						warnings.add(message);
//						responseMessage.setErrors(errors);
//						responseMessage.setSuccess("FAILED");
						log.warn("Error occurred:{} while deleting fabric workspace project {} ", id);
//						return responseMessage;
				}
			}
			if(existingWorkspace!=null && existingWorkspace.getStatus()!=null ) {
				if(existingWorkspace.getStatus().getEntitlements()!=null && !existingWorkspace.getStatus().getEntitlements().isEmpty()) {
					for(EntitlementDetailsVO entitlement : existingWorkspace.getStatus().getEntitlements()) {
						if(entitlement!=null && ConstantsUtility.CREATED_STATE.equalsIgnoreCase(entitlement.getState())) {
							GenericMessage deleteEntitlementResponse = identityClient.deleteEntitlement(entitlement.getEntitlementId());
							if(deleteEntitlementResponse.getErrors()!=null) {
								errors.addAll(deleteEntitlementResponse.getErrors());
							}
							if(deleteEntitlementResponse.getWarnings()!=null) {
								warnings.addAll(deleteEntitlementResponse.getWarnings());
							}
						}
					}
				}
				if(existingWorkspace.getStatus().getRoles()!=null && !existingWorkspace.getStatus().getRoles().isEmpty()) {
					for(RoleDetailsVO role : existingWorkspace.getStatus().getRoles()) {
						if(role!=null && ConstantsUtility.CREATED_STATE.equalsIgnoreCase(role.getState())) {
							GenericMessage deleteRoleResponse = identityClient.deleteRole(role.getName());
							if(deleteRoleResponse.getErrors()!=null) {
								errors.addAll(deleteRoleResponse.getErrors());
							}
							if(deleteRoleResponse.getWarnings()!=null) {
								warnings.addAll(deleteRoleResponse.getWarnings());
							}
						}
					}
				}
			}
			existingWorkspace.getStatus().setState(ConstantsUtility.DELETED_STATE);
			existingWorkspace.setLastModifiedOn(new Date());
			existingWorkspace.setDeletedOn(new Date());
			jpaRepo.save(assembler.toEntity(existingWorkspace));
			responseMessage.setSuccess("SUCCESS");
			responseMessage.setErrors(errors);
			responseMessage.setWarnings(warnings);
			return responseMessage;
		}catch(Exception e) {
			MessageDescription message = new MessageDescription();
			message.setMessage("Failed to delete workspace with error : " + e.getMessage());
			errors.add(message);
			responseMessage.setErrors(errors);
			responseMessage.setSuccess("FAILED");
			log.error("Error occurred:{} while deleting fabric workspace project {} ", id);
			return responseMessage;
		}
	}
	

	@Override
	@Transactional
	public FabricWorkspaceVO updateFabricProject(FabricWorkspaceVO existingFabricWorkspace, List<MessageDescription> errors) {
		WorkspaceUpdateDto updateRequest = new WorkspaceUpdateDto();
		try {
			updateRequest.setDescription(existingFabricWorkspace.getDescription());
			updateRequest.setDisplayName(existingFabricWorkspace.getName());
			WorkspaceDetailDto updateResponse = fabricWorkspaceClient.updateWorkspace(existingFabricWorkspace.getId(), updateRequest);
		}catch(Exception e) {
			log.error("Failed to update project {} details in MicrosoftFabric, Will be updated in next action.", existingFabricWorkspace.getId());
		}
		String currentWorkspaceRegion = null;
		String newWorkspaceRegion = null;

		FabricWorkspaceVO dbWorkspaceEntity = getById(existingFabricWorkspace.getId());
		if(dbWorkspaceEntity.getProjectId() != null && !dbWorkspaceEntity.getProjectId().isEmpty()) {
			ADAProjectsNsql projectEntity = adaProjectsRepo.findByProjectId(dbWorkspaceEntity.getProjectId());
			if(projectEntity != null && projectEntity.getData().getRegion() != null){
				currentWorkspaceRegion = projectEntity.getData().getRegion();
			}
		}

		if(existingFabricWorkspace.getProjectId() != null && !existingFabricWorkspace.getProjectId().isEmpty()) {
			ADAProjectsNsql projectEntity = adaProjectsRepo.findByProjectId(existingFabricWorkspace.getProjectId());
			if(projectEntity != null && projectEntity.getData().getRegion() != null){
				newWorkspaceRegion = projectEntity.getData().getRegion();
			}
		}

		if(currentWorkspaceRegion != null && newWorkspaceRegion != null && !currentWorkspaceRegion.equalsIgnoreCase(newWorkspaceRegion)) {
			log.info("User is trying to migrate the workspace {} from region {} to region {}, which is not allowed. Reverting the projectId to the previous value.", existingFabricWorkspace.getId(), currentWorkspaceRegion, newWorkspaceRegion);
			errors.add(new MessageDescription("User is trying to migrate the workspace " + existingFabricWorkspace.getId() + " from region " + currentWorkspaceRegion + " to region " + newWorkspaceRegion + ", which is not allowed. Reverting the projectId to the previous value."));
			throw new IllegalArgumentException("User is trying to migrate the workspace " + existingFabricWorkspace.getId() + " from region " + currentWorkspaceRegion + " to region " + newWorkspaceRegion + ", which is not allowed. Reverting the projectId to the previous value.");
		}

		updateFabricWorkspaceCapacity(existingFabricWorkspace, existingFabricWorkspace.getCapacity());
		ErrorResponseDto assignCapacityResponse = fabricWorkspaceClient.assignCapacity(existingFabricWorkspace.getId(), existingFabricWorkspace.getCapacity().getId());
		if(assignCapacityResponse!=null && assignCapacityResponse.getErrorCode()!=null && 
		("500".equalsIgnoreCase(assignCapacityResponse.getErrorCode()) || "Failed".equalsIgnoreCase(assignCapacityResponse.getErrorCode()))) {
			existingFabricWorkspace.setCapacity(null);
			log.error("Failed to assign capacity, please reassign or update workspace to assign capacity automatically.");
			errors.add(new MessageDescription("Failed to assign capacity, please contact the ADA team for the capacity assignment."));
		}
		FabricWorkspaceNsql updatedEntity = assembler.toEntity(existingFabricWorkspace);
		updateTags(existingFabricWorkspace);
		jpaRepo.save(updatedEntity);
		return existingFabricWorkspace;
	}
	
	private void updateTags(FabricWorkspaceVO vo) {
		List<String> tags = vo.getTags();
		if (tags != null && !tags.isEmpty()) {
			tags.forEach(tag -> {
				TagVO existingTagVO = tagService.getByUniqueliteral("name", tag);
				if (existingTagVO != null && existingTagVO.getName() != null
						&& existingTagVO.getName().equalsIgnoreCase(tag))
					return;
				else {
					TagVO newTagVO = new TagVO();
					newTagVO.setId(null);
					newTagVO.setName(tag);
					tagService.create(newTagVO);
				}
			});
		}
	}

	@Override
	public void populateLeanIXDetailsFromProject(FabricWorkspaceVO workspace) {
		String projectId = workspace.getProjectId();
		if (projectId == null || projectId.isBlank()) {
			return;
		}
		ADAProjectsNsql adaProject = adaProjectsRepo.findbyUniqueLiteral("projectID", projectId);
		if (adaProject == null || adaProject.getData() == null) {
			log.warn("ADA project not found for projectId {}, skipping leanIX population", projectId);
			return;
		}
		ADAProjectDetails projectData = adaProject.getData();
		if (projectData.getCostCenter() != null && !projectData.getCostCenter().isBlank()) {
			workspace.setCostCenter(projectData.getCostCenter());
		}
		if (projectData.getInternalOrder() != null && !projectData.getInternalOrder().isBlank()) {
			workspace.setInternalOrder(projectData.getInternalOrder());
		}
		String leanIXId = projectData.getLeanIX();
		if (leanIXId == null || leanIXId.isBlank()) {
			log.info("No leanIX value on project {}, skipping leanIX population", projectId);
			return;
		}
		List<PlanningITApiItemVO> planningITItems = planningITClient.searchPlanningIT(leanIXId);
		if (planningITItems != null && !planningITItems.isEmpty()) {
			PlanningITApiItemVO matched = planningITItems.stream()
					.filter(item -> leanIXId.equalsIgnoreCase(item.getId()))
					.findFirst()
					.orElse(planningITItems.get(0));
			workspace.setAppId(matched.getId());
			LeanIXDetailsVO details = new LeanIXDetailsVO();
			details.setAppReferenceStr(matched.getAppReferenceStr());
			details.setName(matched.getName());
			details.setShortName(matched.getShortName());
			details.setObjectState(matched.getObjectState());
			details.setProviderOrgRefstr(matched.getProviderOrgRefstr());
			details.setProviderOrgId(matched.getProviderOrgId());
			details.setProviderOrgShortname(matched.getProviderOrgShortname());
			details.setProviderOrgDeptid(matched.getProviderOrgDeptid());
			workspace.setLeanIXDetails(details);
		} else {
			log.warn("No PlanningIT entry found for leanIX id {}, using project leanIX as appId", leanIXId);
			workspace.setAppId(leanIXId.trim());
			workspace.setLeanIXDetails(null);
		}
	}

	@Override
	@Transactional
	public GenericMessage deleteLakehouse(String id, String lakehouseId) {
		GenericMessage responseMessage = new GenericMessage();
		List<MessageDescription> errors = new ArrayList<>();
		List<MessageDescription> warnings = new ArrayList<>();
		try {
			ErrorResponseDto deleteResponse = fabricWorkspaceClient.deleteLakehouse(id, lakehouseId);
			if(deleteResponse!=null && deleteResponse.getMessage() != null) {
					MessageDescription message = new MessageDescription();
					message.setMessage(deleteResponse.getMessage());
					errors.add(message);
					responseMessage.setErrors(errors);
					responseMessage.setSuccess("FAILED");
					log.error("Error occurred:{} while deleting fabric workspace lakehouse {} ", id,lakehouseId);
					return responseMessage;
			}
			responseMessage.setSuccess("SUCCESS");
			responseMessage.setErrors(errors);
			responseMessage.setWarnings(warnings);
			return responseMessage;
		}catch(Exception e) {
			MessageDescription message = new MessageDescription();
			message.setMessage("Failed to delete lakehouse for workspace with error : " + e.getMessage());
			errors.add(message);
			responseMessage.setErrors(errors);
			responseMessage.setSuccess("FAILED");
			log.error("Error occurred:{} while deleting fabric workspace {} lakehouse {} ", id, lakehouseId);
			return responseMessage;
		}
	}
	
	@Override
	@Transactional
	public GenericMessage deleteLakehouseS3Shortcut(String id, String lakehouseId, String shortcutName) {
		GenericMessage responseMessage = new GenericMessage();
		List<MessageDescription> errors = new ArrayList<>();
		List<MessageDescription> warnings = new ArrayList<>();
		try {
			ErrorResponseDto deleteResponse = fabricWorkspaceClient.deleteShortcut(id, lakehouseId,shortcutName);
			if(deleteResponse!=null && deleteResponse.getMessage() != null) {
					MessageDescription message = new MessageDescription();
					message.setMessage(deleteResponse.getMessage());
					errors.add(message);
					responseMessage.setErrors(errors);
					responseMessage.setSuccess("FAILED");
					log.error("Error occurred: while deleting fabric workspace id {} lakehouse {} shortcut {} ", id, lakehouseId, shortcutName);
					return responseMessage;
			}
			responseMessage.setSuccess("SUCCESS");
			responseMessage.setErrors(errors);
			responseMessage.setWarnings(warnings);
			return responseMessage;
		}catch(Exception e) {
			MessageDescription message = new MessageDescription();
			message.setMessage("Failed to delete shortcut for workspace lakehouse with error : " + e.getMessage());
			errors.add(message);
			responseMessage.setErrors(errors);
			responseMessage.setSuccess("FAILED");
			log.error("Error occurred: while deleting fabric workspace id {} lakehouse {} shortcut {} ", id, lakehouseId, shortcutName);
			return responseMessage;
		}
	}

	@Override
	public GenericMessage createLakehouse(String id,  FabricLakehouseCreateRequestVO createRequestVO) {
		GenericMessage responseMessage = new GenericMessage();
		List<MessageDescription> errors = new ArrayList<>();
		List<MessageDescription> warnings = new ArrayList<>();
		CreateLakehouseDto createLakehouseDto = new CreateLakehouseDto();
		try {
			createLakehouseDto.setDescription(createRequestVO.getDescription());
			createLakehouseDto.setDisplayName(createRequestVO.getName());
			LakehouseResponseDto createResponse = fabricWorkspaceClient.createLakehouse(id, createLakehouseDto);
			if(createResponse!=null && createResponse.getMessage() != null) {
					MessageDescription message = new MessageDescription();
					message.setMessage(createResponse.getMessage());
					errors.add(message);
					responseMessage.setErrors(errors);
					responseMessage.setSuccess("FAILED");
					log.error("Error occurred:{} while creating fabric workspace lakehouse {} ", id);
					return responseMessage;
			}
			responseMessage.setSuccess("SUCCESS");
			responseMessage.setErrors(errors);
			responseMessage.setWarnings(warnings);
			return responseMessage;
		}catch(Exception e) {
			MessageDescription message = new MessageDescription();
			message.setMessage("Failed to creating lakehouse for workspace with error : " + e.getMessage());
			errors.add(message);
			responseMessage.setErrors(errors);
			responseMessage.setSuccess("FAILED");
			log.error("Error occurred:{} while creating fabric workspace {} lakehouse {} ", id, createRequestVO.getName());
			return responseMessage;
		}
	}

	@Override
	public GenericMessage createLakehouseS3Shortcut(String id, String lakehouseId,
			 ShortcutCreateRequestVO createRequestVO, String email) {
		GenericMessage responseMessage = new GenericMessage();
		List<MessageDescription> errors = new ArrayList<>();
		List<MessageDescription> warnings = new ArrayList<>();
		LakehouseS3ShortcutDto createLakehouseS3ShortcutDto = new LakehouseS3ShortcutDto();
		String connectionId = "";
		String randomSeriesNumber = UUID.randomUUID().toString();
		try {
			CreateDatasourceRequestDto createDatsourceReqDto = new CreateDatasourceRequestDto();
			createDatsourceReqDto.setDatasourcename(shortcutNameprefix+createRequestVO.getBucketname() + "_" + randomSeriesNumber);
			createDatsourceReqDto.setDatasourceType("extension");
			String connectionDetails = "{\"extensionDataSourceKind\": \"AmazonS3Compatible\",\"extensionDataSourcePath\": \"" + shortcutLocation + "\"}";
			createDatsourceReqDto.setConnectionDetails(connectionDetails);
			
			CredentialDetailsDto credentialsDto = new CredentialDetailsDto();
			credentialsDto.setCredentialType(datasourceCredentialType);
			credentialsDto.setEncryptedConnection(datasourceEncryptedConnection);
			credentialsDto.setEncryptionAlgorithm(datasourceEncryptionAlgorithm);
			credentialsDto.setPrivacyLevel("Organizational");
			
			String credentialsEncryptedString = "";
			credentialsEncryptedString = encryptionUtil.encryptCredentialDetails(createRequestVO.getAccessKey(), createRequestVO.getSecretKey());
			if(credentialsEncryptedString == null || "".equalsIgnoreCase(credentialsEncryptedString)) {
				MessageDescription message = new MessageDescription();
				message.setMessage("Failed to create shortcut, error occured while encrypting connection details with gateway's public key. Please retry again after a while.");
				errors.add(message);
				responseMessage.setErrors(errors);
				responseMessage.setSuccess("FAILED");
				log.error("Failed to create shortcut for workspace {} and lakehouse {} , error occured while encrypting connection details with gateway's public key", id, lakehouseId);
				return responseMessage;
			}
			credentialsDto.setCredentials(credentialsEncryptedString);
			
			credentialsDto.setSkipTestConnection(true);
			credentialsDto.setUseEndUserOAuth2Credentials(false);
			
			createDatsourceReqDto.setCredentialDetails(credentialsDto);
			DatasourceResponseDto createResponse = fabricWorkspaceClient.createDatasourceConnection(id, createDatsourceReqDto);
			if(createResponse!=null && createResponse.getMessage() != null || createResponse==null || (createResponse!=null && (createResponse.getId() ==null || "".equalsIgnoreCase(createResponse.getId())))) {
					MessageDescription message = new MessageDescription();
					message.setMessage(createResponse.getMessage());
					errors.add(message);
					responseMessage.setErrors(errors);
					responseMessage.setSuccess("FAILED");
					log.error("Error occurred:{} while creating fabric workspace datasource connection for shortcut {} ", id);
					return responseMessage;
			}
			connectionId = createResponse.getId();
			
			try {
				GenericMessage addUserToConnectionResponse = fabricWorkspaceClient.addUserToDatasource(connectionId,email);
				if(addUserToConnectionResponse!=null && addUserToConnectionResponse.getErrors()!=null) {
					warnings.addAll(addUserToConnectionResponse.getErrors());
					warnings.addAll(addUserToConnectionResponse.getWarnings());
				}
			}catch(Exception e) {
				MessageDescription message = new MessageDescription();
				message.setMessage("Failed to add user to datasource connection " + connectionId + ". Please contact admin to add manually.");
				warnings.add(message);
			}
			
		}catch(Exception e) {
			MessageDescription message = new MessageDescription();
			message.setMessage("Error occured while creating connection. Failed to creating lakehouse  s3 shortcut for workspace with error : " + e.getMessage());
			errors.add(message);
			responseMessage.setErrors(errors);
			responseMessage.setSuccess("FAILED");
			log.error("Error occurred:{} while creating connection for fabric s3 shortcut {} for workspace {} lakehouse {} ",createRequestVO.getBucketname(), id, lakehouseId);
			return responseMessage;
		}
		
		try {
			
			createLakehouseS3ShortcutDto.setName( shortcutNameprefix + randomSeriesNumber);
			createLakehouseS3ShortcutDto.setPath("Files/");
			ShortcutTargetDto targetDto = new ShortcutTargetDto();
			S3CompatibleTargetDto s3Target = new S3CompatibleTargetDto();
			s3Target.setBucket(createRequestVO.getBucketname());
			s3Target.setConnectionId(connectionId);
			s3Target.setLocation(shortcutLocation);
			s3Target.setSubpath("");
			targetDto.setS3Compatible(s3Target);
			
			createLakehouseS3ShortcutDto.setTarget(targetDto);
			LakehouseS3ShortcutResponseDto createResponse = fabricWorkspaceClient.createShortcut(id, lakehouseId, createLakehouseS3ShortcutDto);
			if(createResponse!=null && createResponse.getMessage() != null) {
					MessageDescription message = new MessageDescription();
					message.setMessage(createResponse.getMessage());
					errors.add(message);
					responseMessage.setErrors(errors);
					responseMessage.setSuccess("FAILED");
					log.error("Error occurred:{} while creating fabric workspace lakehouse s3 shortcut {} ", id);
					return responseMessage;
			}
			responseMessage.setSuccess("SUCCESS");
			responseMessage.setErrors(errors);
			responseMessage.setWarnings(warnings);
			return responseMessage;
		}catch(Exception e) {
			MessageDescription message = new MessageDescription();
			message.setMessage("Failed to creating lakehouse  s3 shortcut for workspace with error : " + e.getMessage());
			errors.add(message);
			responseMessage.setErrors(errors);
			responseMessage.setSuccess("FAILED");
			log.error("Error occurred:{} while creating fabric  s3 shortcut {} for workspace {} lakehouse {} ",createRequestVO.getBucketname(), id, lakehouseId);
			return responseMessage;
		}
	}

	@Override
	public FabricShortcutsCollectionVO getLakehouseS3Shortcuts(String id, String lakehouseId) {
		FabricShortcutsCollectionVO collectionVO = new FabricShortcutsCollectionVO();
		LakehouseS3ShortcutCollectionDto collection = fabricWorkspaceClient.listLakehouseshortcuts(id, lakehouseId);
		if(collection!=null && collection.getValue()!=null && !collection.getValue().isEmpty()) {
			Integer totalRecords = collection.getValue().size();
			collectionVO.setTotalCount(totalRecords);
			List<ShortcutVO> records = new ArrayList<>();
			records = collection.getValue().stream().map(n -> assembler.toLakehouseShortcutVOFromDto(n)).collect(Collectors.toList());
			collectionVO.setRecords(records);
		}else {
			collectionVO.setTotalCount(0);
			collectionVO.setRecords(new ArrayList<>());
		}
		return collectionVO;
	}
	
	@Override
    public GenericMessage requestRoles(FabricWorkspaceRoleRequestVO roleRequestVO, String userId){
        GenericMessage response = new GenericMessage();
        List<MessageDescription> errors = new ArrayList<>();
        List<MessageDescription> warnings = new ArrayList<>();
 
        try{
            List<RolesVO> roleList = roleRequestVO.getData().getRoleList();
            for(RolesVO role : roleList){
                UserRoleRequestDto roleRequestDto = new UserRoleRequestDto();
                roleRequestDto.setReason(roleRequestVO.getData().getReason());
                roleRequestDto.setValidFrom(role.getValidFrom());
                roleRequestDto.setValidTo(role.getValidTo());
                HttpStatus status = identityClient.RequestRoleForUser(roleRequestDto, userId, role.getRoleID());
                if(!status.is2xxSuccessful()){
					log.error("Failed to request role for role id : {} with status code : {}  for the user : {}", role.getRoleID(), status.value(), userId);
                    warnings.add(new MessageDescription("Failed to request role for role id : "+role.getRoleID()+ " for the user: " + userId + " please request role manually or try after sometime"));
                }
            }
        }
        catch(Exception e){
            errors.add(new MessageDescription("Failed to request roles for the user  with exception " + e.getMessage()));
            response.setErrors(errors);
            response.setSuccess("FAILED");
            log.error("Failed to request role  Fabric workspace with exception {} ",e.getMessage());
            return response;
        }
        response.setSuccess(!warnings.isEmpty() ? "WARNING" : "SUCCESS");
        response.setWarnings(warnings);
        response.setErrors(errors);
        return response;
    }

	@Override
	public GenericMessage createGenericRole(CreateRoleRequestVO roleRequestVO, CreatedByVO requestUser){
		GenericMessage response = new GenericMessage();
		List<MessageDescription> errors = new ArrayList<>();
		List<MessageDescription> warnings = new ArrayList<>();
		response.setErrors(errors);
		response.setWarnings(warnings);
		try{
			String rawName = roleRequestVO.getData().getRoleName();
			String roleId = sanitizeRoleId(rawName);
			String userId = requestUser.getId();
			if (roleId == null || roleId.isEmpty()) {
				response.setSuccess("BAD_REQUEST");
				errors.add(new MessageDescription("Failed to create role : Invalid role ID."));
				return response;
			}

			CreateRoleResponseDto existingRole = identityClient.getRole(roleId);
			if (existingRole != null && existingRole.getId() != null) {
				if (!isRoleOwnedBy(roleId, userId)) {
					errors.add(new MessageDescription("Failed to create role : Role Already Exists."));
					response.setSuccess("CONFLICT");
					log.error("Failed to create role, Role Already Exists");
					return response;
				}
				log.info("Resuming setup for existing Alice role {}", roleId);
			} else {
				RoleDetailsVO roleDetail = callGenericRoleCreate(rawName, userId,
						roleRequestVO.getData().isIsDynamic());
				if (roleDetail == null || !ConstantsUtility.CREATED_STATE.equalsIgnoreCase(roleDetail.getState())) {
					response.setSuccess("FAILED");
					errors.add(new MessageDescription(
							"Failed to create role : Error occured while creating role, please try again."));
					return response;
				}
				roleId = roleDetail.getId();
			}

			final String setupRoleId = roleId;
			final boolean isDynamic = roleRequestVO.getData().isIsDynamic();
			List<String> failedSteps = new ArrayList<>();
			try {
				saveCreatedRoleDetails(setupRoleId, requestUser, isDynamic);
			} catch (PersistenceException e) {
				log.warn("Error occured while saving the created role in DB: {}", e.getMessage());
				failedSteps.add("saving the role in DnA");
			}

			if (!retryAliceStep("role owner privilege", setupRoleId,
					() -> isOkOrConflict(identityClient.AssignRoleOwnerPrivilegesToCreator(userId, setupRoleId)))) {
				failedSteps.add("role owner privilege");
			}

			boolean assignerOk = retryAliceStep("global role assigner privilege", setupRoleId,
					() -> isOkOrConflict(identityClient.AssignGlobalRoleAssignerPrivilegesToCreator(userId, setupRoleId)));
			if (!assignerOk) {
				failedSteps.add("global role assigner privilege");
			}

			boolean techAssignerOk = retryAliceStep("global role assigner privilege for the technical user", setupRoleId,
					() -> isOkOrConflict(identityClient.AssignGlobalRoleAssignerPrivilegesToCreator(fabricTechUserId, setupRoleId)));
			if (!techAssignerOk) {
				failedSteps.add("global role assigner privilege for the technical user");
			}

			if (assignerOk && techAssignerOk) {
				if (!retryAliceStep("role approver privilege", setupRoleId,
						() -> isOkOrConflict(identityClient.AssignRoleApproverPrivilegesToCreator(userId, setupRoleId)))) {
					failedSteps.add("role approver privilege");
				}
			} else {
				failedSteps.add("role approver privilege");
			}

			final String[] entitlementId = new String[1];
			boolean entitlementCreated = retryAliceStep("entitlement creation", setupRoleId, () -> {
				EntitlementDetailsVO entitlement = callGenericEntitlementCreate(rawName);
				if (entitlement != null && ConstantsUtility.CREATED_STATE.equalsIgnoreCase(entitlement.getState())
						&& entitlement.getEntitlementId() != null) {
					entitlementId[0] = entitlement.getEntitlementId();
					return true;
				}
				return false;
			});
			if (!entitlementCreated) {
				failedSteps.add("entitlement creation");
				failedSteps.add("entitlement assignment");
			} else if (!retryAliceStep("entitlement assignment", setupRoleId,
					() -> isOkOrConflict(identityClient.AssignEntitlementToRole(entitlementId[0], setupRoleId)))) {
				failedSteps.add("entitlement assignment");
			}

			if (failedSteps.isEmpty()) {
				response.setSuccess("SUCCESS");
			} else {
				response.setSuccess("FAILED");
				errors.add(new MessageDescription("Role " + setupRoleId
						+ " was created in Alice, but these setup steps failed: "
						+ String.join(", ", failedSteps)
						+ ". Click Create Role again with the same Role ID to complete the setup."));
			}
			return response;
		}catch(Exception e){
			log.error("Failed to create Alice role", e);
			errors.clear();
			errors.add(new MessageDescription("Failed to create role, please try again."));
			response.setSuccess("FAILED");
            return response;
		}
	}

	public CreateEntitlementRequestDto prepareGenericEntitlementCreateRequestDto(String entitlementName) {
		CreateEntitlementRequestDto entitlementRequestDto = new CreateEntitlementRequestDto();
		entitlementRequestDto.setType(ConstantsUtility.ENTITLEMENT_TYPE);
		entitlementRequestDto.setEntitlementId(sanitizeRoleId(entitlementName).replace(".", ""));
		entitlementRequestDto.setDisplayName(entitlementName);
		entitlementRequestDto.setDescription("Generic DNA Entitlement");
		entitlementRequestDto.setDataClassification(ConstantsUtility.DATACLASSIFICATION_CONFIDENTIAL);
		entitlementRequestDto.setDataClassificationInherited(false);
		entitlementRequestDto.setConnectivity(false);
		if (accountTypesConfig != null && !accountTypesConfig.trim().isEmpty()) {
			entitlementRequestDto.setMapAsEidGroup(true);
			List<AccountTypeDto> accountTypes = new ArrayList<>();
			for (String accountType : accountTypesConfig.split(",")) {
				String[] parts = accountType.trim().split(":");
				if (parts.length == 2) {
					accountTypes.add(new AccountTypeDto(parts[0].trim(), parts[1].trim()));
				}
			}
			entitlementRequestDto.setAccountTypes(accountTypes);
		}
		return entitlementRequestDto;
	}
	
	public EntitlementDetailsVO callGenericEntitlementCreate(String entitlementName) {
		CreateEntitlementRequestDto createRequestDto = this.prepareGenericEntitlementCreateRequestDto(entitlementName);
		EntitlementDetailsVO requestedEntitlement = new EntitlementDetailsVO();
		requestedEntitlement.setDisplayName(entitlementName);
		requestedEntitlement.setState(ConstantsUtility.PENDING_STATE);
		try {
			log.info("Calling identity management system to add Generic entitlement");
			EntiltlemetDetailsDto getResponse = identityClient.getEntitlement(createRequestDto.getEntitlementId());
			if (!isFoundEntitlement(getResponse)) {
				getResponse = identityClient.getEntitlement(createRequestDto.getDisplayName());
			}
			if(isFoundEntitlement(getResponse)) {
				requestedEntitlement.setEntitlementId(getResponse.getEntitlementId() != null
						? getResponse.getEntitlementId() : createRequestDto.getEntitlementId());
				requestedEntitlement.setState(ConstantsUtility.CREATED_STATE);
				log.info("Called identity management system to get generic entitlement. Entitlement fetched successfully with id {} ",
						requestedEntitlement.getEntitlementId());
				return requestedEntitlement;
			}
			EntiltlemetDetailsDto entitlementCreateResponse = identityClient.createEntitlement(createRequestDto);
			if(entitlementCreateResponse!=null && entitlementCreateResponse.getEntitlementId()!=null) {
				requestedEntitlement.setEntitlementId(entitlementCreateResponse.getEntitlementId());
				requestedEntitlement.setState(ConstantsUtility.CREATED_STATE);
				log.info("Called identity management system to add generic entitlement. Entitlement created successfully with id {} ", entitlementCreateResponse.getEntitlementId());
			}else {
				EntiltlemetDetailsDto recoveredEntitlement = identityClient.getEntitlement(createRequestDto.getEntitlementId());
				if (isFoundEntitlement(recoveredEntitlement)) {
					requestedEntitlement.setEntitlementId(recoveredEntitlement.getEntitlementId() != null
							? recoveredEntitlement.getEntitlementId() : createRequestDto.getEntitlementId());
					requestedEntitlement.setState(ConstantsUtility.CREATED_STATE);
				} else {
					requestedEntitlement.setState(ConstantsUtility.FAILED_STATE);
					log.info("Called identity management system to add generic entitlement: {}. Entitlement creation failed with unknown error",
							entitlementName);
				}
			}
		}catch(Exception e) {
			requestedEntitlement.setState(ConstantsUtility.FAILED_STATE);
			log.error("Called identity management system to add generic entitlement. Failed to create entitlement with error {} ", e.getMessage());
		}
		return requestedEntitlement;
	}

	private boolean isFoundEntitlement(EntiltlemetDetailsDto entitlement) {
		return entitlement != null
				&& (entitlement.getEntitlementId() != null || entitlement.getUuid() != null);
	}

	private boolean retryAliceStep(String stepName, String roleId, BooleanSupplier step) {
		int attempts = Math.max(1, aliceRetryMaxAttempts);
		for (int attempt = 1; attempt <= attempts; attempt++) {
			try {
				if (step.getAsBoolean()) {
					return true;
				}
			} catch (Exception e) {
				String message = e.getMessage() == null ? ""
						: e.getMessage().replaceAll("(?i)(bearer|basic)\\s+[^\\s,;]+", "$1 [REDACTED]")
								.replaceAll("(?i)((?:access|refresh|id)?[_-]?token|client[_-]?secret|api[_-]?key)\\s*[:=]\\s*[^\\s,;&]+",
										"$1=[REDACTED]")
								.replaceAll("[\\r\\n]", " ");
				log.warn("Alice setup step {} failed for role {} on attempt {} with {}: {}",
						stepName, roleId, attempt, e.getClass().getSimpleName(), message);
			}
			long backoffMillis = aliceRetryBackoffMillis * attempt;
			if (attempt < attempts && backoffMillis > 0) {
				try {
					Thread.sleep(backoffMillis);
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
					return false;
				}
			}
		}
		return false;
	}

	private static boolean isOkOrConflict(HttpStatus status) {
		return status != null && (status.is2xxSuccessful() || status == HttpStatus.CONFLICT);
	}

	private boolean isRoleOwnedBy(String roleId, String userId) {
		try {
			Optional<AuthoriserRolesNsql> roleInDna = rolesJpaRepo.findById(roleId);
			if (roleInDna != null && roleInDna.isPresent()) {
				AuthoriserRoleDeatils roleData = roleInDna.get().getData();
				List<UserDetails> owners = roleData == null ? null : roleData.getOwnerDetails();
				if (owners != null && owners.stream().anyMatch(owner -> owner != null && owner.getId() != null
						&& userId != null && owner.getId().equalsIgnoreCase(userId))) {
					return true;
				}
			}

			AuthoriserRoleDetailsVO aliceRole = identityClient.getRoleDetails(roleId);
			List<MembersVO> roleOwners = aliceRole == null ? null : aliceRole.getRoleOwners();
			return roleOwners != null && roleOwners.stream().anyMatch(owner -> owner != null && owner.getId() != null
					&& userId != null && owner.getId().equalsIgnoreCase(userId));
		} catch (Exception e) {
			return false;
		}
	}

	public CreateRoleRequestDto prepareGenericRoleCreateRequestDto(String roleName, boolean isDynamic) {
		String[] communityAvailabilitySplits = communityAvailability.split(",");
		AccessReviewDto accessReview = new AccessReviewDto();
		accessReview.setEnabled(true);
		accessReview.setStartDate(formatter.format(new Date()));
		List<ReviewerConfigDto> reviewersConfig = new ArrayList<>();
		for (String community : communityAvailabilitySplits) {
			ReviewerConfigDto roleApprover = new ReviewerConfigDto();
			roleApprover.setType("ROLE_APPROVER");
			roleApprover.setUserCommunity(community.trim());
			reviewersConfig.add(roleApprover);
		}
		accessReview.setReviewerConfigs(reviewersConfig);
		
		WorkflowDefinitionDto workflow = new WorkflowDefinitionDto();
		workflow.setId(Integer.valueOf(workflowDefinitionId));
		
		CreateRoleRequestDto roleRequestDto = new CreateRoleRequestDto();
		roleRequestDto.setAccessReview(accessReview);
		
		roleRequestDto.setCommunityAvailability(Arrays.asList(communityAvailabilitySplits));
		roleRequestDto.setDataClassification("CONFIDENTIAL");
		roleRequestDto.setDefaultValidityType("OPTIONAL");
		roleRequestDto.setDeprovisioning(false);
		roleRequestDto.setDescription("Generic DNA role");
		roleRequestDto.setDynamic(isDynamic);
		roleRequestDto.setGlobalCentralAvailable(true);
		roleRequestDto.setId(sanitizeRoleId(roleName));
		roleRequestDto.setJobTitle(false);
		roleRequestDto.setMarketAvailabilities(new ArrayList<>());
		roleRequestDto.setName(sanitizeRoleName(roleName));
		roleRequestDto.setNeedsAdditionalSelfRequestApproval(false);
		roleRequestDto.setNeedsCustomScopes(false);
		roleRequestDto.setNeedsOrgScopes(false);
		roleRequestDto.setNotificationsActive(true);
		roleRequestDto.setOrganizationAvailabilities(new ArrayList<>());
		roleRequestDto.setRoleType("BUSINESS");
		roleRequestDto.setSelfRequestable(true);
		roleRequestDto.setWorkflowBased(true);
		roleRequestDto.setWorkflowDefinition(workflow);
		return roleRequestDto;
	}
	
	public RoleDetailsVO callGenericRoleCreate(String roleName, String creatorId, boolean isDynamic) {
		CreateRoleRequestDto createRequestDto = this.prepareGenericRoleCreateRequestDto(roleName, isDynamic);
		RoleDetailsVO createRoleVO = new RoleDetailsVO();
		createRoleVO.setName(roleName);
		try {
			log.info("Calling identity management system to add generic role");
			CreateRoleResponseDto createRoleResponseDto = identityClient.createRole(createRequestDto,creatorId);
			if(createRoleResponseDto!=null && createRoleResponseDto.getId()!=null) {
				createRoleVO.setId(createRoleResponseDto.getId());
				createRoleVO.setLink(identityRoleUrl +roleName);
				createRoleVO.setState(ConstantsUtility.CREATED_STATE);
				log.info("Called identity management system to add generic role. Role created successfully with id {} ", createRoleResponseDto.getId());
			}else {
				createRoleVO.setState(ConstantsUtility.FAILED_STATE);
				log.info("Called identity management system to add generic role: {}. Role create failed with unknown error", roleName);
			}
		}catch(Exception e) {
			createRoleVO.setState(ConstantsUtility.FAILED_STATE);
			log.error("Called identity management system to add generic role. Failed to create role with error {} ", e.getMessage());
		}
		return createRoleVO;
	}

	@Override
	public boolean canCreateAliceRole(String userId, boolean isCodespaceAdmin) {
		if (isCodespaceAdmin) {
			return true;
		}

		try {
			if (customRepo.existsByCreator(userId)) {
				return true;
			}

			if (codeServerClient.isCodespaceProjectOwnerOrAdmin()) {
				return true;
			}

			return AliceRoleCreationPolicy.hasWorkspaceAdminEntitlement(
					identityClient.getAllUserEntitlements(userId), applicationId, subgroupPrefix);
		} catch (Exception e) {
			log.warn("Failed to determine Alice role creation eligibility for user {}", userId);
			return false;
		}
	}

	@Override
	public boolean isRoleOwner(String roleId, String userId) {
		return rolesJpaRepo.findById(roleId)
				.map(role -> role.getData() != null && role.getData().getOwnerDetails() != null
						&& role.getData().getOwnerDetails().stream()
								.anyMatch(owner -> owner != null && owner.getId() != null
										&& owner.getId().equalsIgnoreCase(userId)))
				.orElse(false);
	}

	@Override
	public DnaRoleCollectionVO getAllUserDnaRoles(String id) {
		DnaRoleCollectionVO dnaRoleCollection = new DnaRoleCollectionVO();
		
		try {
			List<AuthoriserRolesNsql> entities = rolesCustomRepo.getAll(id);
			if (entities == null || entities.isEmpty()) {
				log.warn("No roles found for user {}", id);
				dnaRoleCollection.setRoles(new ArrayList<>()); 
				return dnaRoleCollection; 
			}
			
			List<DnaRolesVO> roles = entities.stream()
				.map(n -> assembler.toDnaRolesVO(n))
				.collect(Collectors.toList());
			
			dnaRoleCollection.setRoles(roles);
			
		} catch (Exception e) {
			log.error("Error getting roles for user {}: {}", id, e.getMessage());
		}
		return dnaRoleCollection;
	}

	@Transactional
	public void saveCreatedRoleDetails(String roleName, CreatedByVO requestUser, Boolean isDynamic)
			throws PersistenceException{
		AuthoriserRolesNsql  roleEntity = new AuthoriserRolesNsql();
		AuthoriserRoleDeatils roleDetails = new AuthoriserRoleDeatils();
		List<UserDetails> ownerDetails = new ArrayList<>();
		try{
		ownerDetails.add(assembler.toUserDetails(requestUser));
		roleDetails.setOwnerDetails(ownerDetails);
		roleDetails.setIsDynamic(isDynamic);
		roleDetails.setAgreementAccepted(true);
		roleDetails.setAgreementUrl(aliceRoleAgreementUrl == null ? null : aliceRoleAgreementUrl.trim());
		roleDetails.setAgreementAcceptedOn(new Date());

		roleEntity.setId(roleName);
		roleEntity.setData(roleDetails);
		
		rolesJpaRepo.save(roleEntity);
		}catch( Exception e){
			log.error("Error saving created role details for role {}: {}", roleName, e.getMessage());
			throw new PersistenceException("Error saving created role details", e);
		}
	}
	@Override
	public AuthoriserRoleDetailsVO getRoleDetails(String roleId){
		AuthoriserRoleDetailsVO roleDetailVO = new  AuthoriserRoleDetailsVO();

		roleDetailVO = identityClient.getRoleDetails(roleId);
		List<MembersVO> members = identityClient.getUsersForRole(roleId);
		roleDetailVO.setRoleMembers(members);
		return roleDetailVO;
	}

	@Override
	public EntraGroupResponseVO getEntraGroupMembers(String roleName) {
		String fullRoleName = "AL_DNA." + roleName;
        MicrosoftGroupDetailDto groupDetail = fabricWorkspaceClient.searchGroup(fullRoleName);
        if (groupDetail == null || groupDetail.getId() == null) {
            return null; 
        }

        MicrosoftGroupMemberCollectionDto memberCollection = fabricWorkspaceClient.getGroupMembers(groupDetail.getId());
        List<EntraGroupMembersVO> memberVOs = new ArrayList<>();
        if (memberCollection != null && memberCollection.getValue() != null) {
            for (MicrosoftGroupMembersDto member : memberCollection.getValue()) {
                EntraGroupMembersVO vo = new EntraGroupMembersVO();
                vo.setId(member.getId());
                vo.setDisplayName(member.getDisplayName());
				vo.setMail(member.getMail());
				if (member.getUserPrincipalName() != null && member.getUserPrincipalName().contains("@")) {
					String shortId = member.getUserPrincipalName().split("@")[0];
					vo.setShortId(shortId);
				}
                memberVOs.add(vo);
            }
        }
		EntraGroupResponseVO response = new EntraGroupResponseVO();
        response.setMembers(memberVOs);
        return response;
	}

	public void createDefaultFolders(String workspaceId){
		List<String> folders = Arrays.asList(defaultFolders);

		for( String folder : folders){
			HttpStatus response = fabricWorkspaceClient.createFolder(workspaceId, folder);
			if(response.is2xxSuccessful()){
				log.info("default folder :{} created sucessfully  for workspace id : {}",folder, workspaceId);
			}else{
				log.info("default folder :{} failed to create  for workspace id : {} with status code : {}", folder,workspaceId,response);
			}
			
		}
	}

	@Override
	@Transactional
	public 	GenericMessage transferOwnership(FabricWorkspaceVO existingFabricWorkspace, CreatedByVO currentOwner, CreatedByVO newOwner){
		existingFabricWorkspace.setCreatedBy(newOwner);
		GenericMessage responses = new GenericMessage();
		List<MessageDescription> errors = new ArrayList<>();
		List<MessageDescription> warnings = new ArrayList<>();
		GenericMessage addUserResponse = fabricWorkspaceClient.addUser(existingFabricWorkspace.getId(),
				newOwner.getEmail());
		if (addUserResponse == null || !"SUCCESS".equalsIgnoreCase(addUserResponse.getSuccess())) {
			log.error("Failed to add user {} to workspace {}", newOwner.getEmail(), existingFabricWorkspace.getId());
			MessageDescription message = new MessageDescription();
			message.setMessage("Failed to add user to created workspace " + existingFabricWorkspace.getName()
					+ " with id" + existingFabricWorkspace.getId() + ". Please contact Admin.");
			errors.add(message);
			responses.setErrors(errors);
			responses.setSuccess("FAILED");
			return responses;
		} else {
			log.info("Successfully added  user {} to workspace {} ", newOwner.getEmail(),
					existingFabricWorkspace.getId());
		}
		List<RoleDetailsVO> roles = existingFabricWorkspace.getStatus().getRoles();
		List<RoleDetailsVO> updatedRoles = new ArrayList<>();
		if (roles != null) {
    		for (RoleDetailsVO role : roles) {
				HttpStatus removeRoleOwnerPrivileges = identityClient.RemoveRoleOwnerPrivilegesToCreator(currentOwner.getId(), role.getId());
				if(removeRoleOwnerPrivileges.is2xxSuccessful()) {
					log.info("Role owner Privilage removed for user {} for role {}",currentOwner.getId(),role.getId());
				}else{
					warnings.add(new MessageDescription("Failed to remove role owner privilage role for user, please contact admin."));
				}
				HttpStatus assignRoleOwnerPrivileges = identityClient.AssignRoleOwnerPrivilegesToCreator(newOwner.getId(), role.getId());
				if(assignRoleOwnerPrivileges.is2xxSuccessful()) {
					role.setRoleOwner(newOwner.getId());
					log.info("Role owner Privilage assigned for user {} for role {}",newOwner.getId(),role.getId());
				}else{
					warnings.add(new MessageDescription("Failed to assign role owner privilage role for user, please contact admin."));
				}
				HttpStatus removeGlobalRoleAssignerPrivilegesStatus = identityClient.RemoveGlobalRoleAssignerPrivilegesToCreator(currentOwner.getId(), role.getId());
				if(removeGlobalRoleAssignerPrivilegesStatus.is2xxSuccessful()) {
					// HttpStatus globalRoleAssignerPrivilegesStatusforTechUser = identityClient.AssignGlobalRoleAssignerPrivilegesToCreator(fabricTechUserId, role.getId());
					// if(globalRoleAssignerPrivilegesStatusforTechUser.is2xxSuccessful()) {
						log.info("Global role assigner privilege removed for user{} for role {}",currentOwner.getId(),role.getId());
					// }else{
					// 	warnings.add(new MessageDescription("Failed to assign global role assigner privilage role for tech user, please contact admin."));
					// }
				}else{
					warnings.add(new MessageDescription("Failed to assign global role assigner privilage role for user, please contact admin."));
				}
				HttpStatus globalRoleAssignerPrivilegesStatus = identityClient.AssignGlobalRoleAssignerPrivilegesToCreator(newOwner.getId(), role.getId());
				if(globalRoleAssignerPrivilegesStatus.is2xxSuccessful()) {
					// HttpStatus globalRoleAssignerPrivilegesStatusforTechUser = identityClient.AssignGlobalRoleAssignerPrivilegesToCreator(fabricTechUserId, role.getId());
					// if(globalRoleAssignerPrivilegesStatusforTechUser.is2xxSuccessful()) {
					role.setGlobalRoleAssigner(newOwner.getId());
					log.info("Global role assigner privilege assigned for user{} for role {}",newOwner.getId(),role.getId());
					// }else{
					// 	warnings.add(new MessageDescription("Failed to assign global role assigner privilage role for tech user, please contact admin."));
					// }
				}else{
					warnings.add(new MessageDescription("Failed to assign global role assigner privilage role for user, please contact admin."));
				}
				HttpStatus removeRoleApproverPrivilegesStatus = identityClient.RemoveRoleApproverPrivilegesToCreator(currentOwner.getId(), role.getId());
				if(removeRoleApproverPrivilegesStatus.is2xxSuccessful()) {
					log.info("Role approver privilege removed for user {} for role {}",currentOwner.getId(),role.getId());
				}else{
					warnings.add(new MessageDescription("Failed to assign role approver privilage role for user, please contact admin."));
				}
				HttpStatus roleApproverPrivilegesStatus = identityClient.AssignRoleApproverPrivilegesToCreator(newOwner.getId(), role.getId());
				if(roleApproverPrivilegesStatus.is2xxSuccessful()) {
					role.setRoleApprover(newOwner.getId());
					log.info("Role approver privilege assigned for user {} for role {}",newOwner.getId(),role.getId());

				}else{
					warnings.add(new MessageDescription("Failed to assign role approver privilage role for user, please contact admin."));
				}
				updatedRoles.add(role);
			}
		}
		existingFabricWorkspace.getStatus().setRoles(updatedRoles);
		try {
			FabricWorkspaceVO updatedRecord = updateFabricProject(existingFabricWorkspace, errors);
			log.info("Fabric workspace {} {}  updated successfully", existingFabricWorkspace.getId(),
					existingFabricWorkspace.getName());
		} catch (Exception e) {
			log.error("Failed to update Fabric workspace {} {} with exception {} ", existingFabricWorkspace.getId(),
					existingFabricWorkspace.getName(), e.getMessage());
		}
		responses.setSuccess("SUCCESS");
		responses.setErrors(errors);
		responses.setWarnings(new ArrayList<>());
		return responses;
	}


	@Override
	public ADAProjectDetailsCollectionVO searchProjects(String projectName) {
		ADAProjectDetailsCollectionVO collection = new ADAProjectDetailsCollectionVO();
		GenericMessage message = new GenericMessage();
		log.info("Received request to search ADA Projects. projectName='{}'", projectName);

		try {
			log.info("Initiating ADA project search in repository. Search term='{}'", projectName);
			List<ADAProjectsNsql> entities = adaProjectsRepo.searchProjectsByName(projectName);
			Date today = getStartOfToday();

			List<ADAProjectDetailsVO> projects = entities.stream()
					.filter(entity -> isProjectActiveOn(entity, today))
					.map(adaProjectsAssemblerssembler::toVo)
					.collect(Collectors.toList());

			collection.setRecords(projects);
			collection.setTotalCount(projects.size());
			message.setSuccess("SUCCESS");
			log.info("Successfully fetched {} ADA Projects from repository for search term='{}'", projects.size(), projectName);

		} catch (Exception e) {
			log.error("Error searching ADA Projects by name: {}", projectName, e);
			message.setSuccess("ERROR");
			message.setErrors(List.of(new MessageDescription("Failed to search projects: " + e.getMessage())));
		}

		collection.responses(message);
		return collection;
	}

	private static final long PLACEHOLDER_INACTIVE_DATE_CUTOFF_MILLIS = 946684800000L; // 2000-01-01T00:00:00Z

	private boolean isProjectActiveOn(ADAProjectsNsql entity, Date today) {
		if (entity == null || entity.getData() == null) {
			return false;
		}
		Date inactiveDate = entity.getData().getInactiveDate();
		return inactiveDate == null || isPlaceholderInactiveDate(inactiveDate)
				|| truncateToStartOfDay(inactiveDate).after(today);
	}

	// An inactiveDate before 2000-01-01 (UTC) is a placeholder, not a real inactivation date
	private boolean isPlaceholderInactiveDate(Date date) {
		return date.getTime() < PLACEHOLDER_INACTIVE_DATE_CUTOFF_MILLIS;
	}

	private Date getStartOfToday() {
		return truncateToStartOfDay(new Date());
	}

	private Date truncateToStartOfDay(Date date) {
		Calendar calendar = Calendar.getInstance();
		calendar.setTime(date);
		calendar.set(Calendar.HOUR_OF_DAY, 0);
		calendar.set(Calendar.MINUTE, 0);
		calendar.set(Calendar.SECOND, 0);
		calendar.set(Calendar.MILLISECOND, 0);
		return calendar.getTime();
	}

	@Override
	public FabricWorkspacesCollectionVO searchWorkspacesLov(int limit, int offset, String searchText) {
		FabricWorkspacesCollectionVO collectionVO = new FabricWorkspacesCollectionVO();
		List<FabricWorkspaceVO> vos = new ArrayList<>();

		if (searchText == null || searchText.trim().isEmpty()) {
			collectionVO.setRecords(vos);
			collectionVO.setTotalCount(0);
			return collectionVO;
		}

		List<FabricWorkspaceNsql> allEntities = customRepo.getAllForAdmin(0, 0, searchText);
		
		if (allEntities != null && !allEntities.isEmpty()) {
			for (FabricWorkspaceNsql entity : allEntities) {
				if (entity != null && !ConstantsUtility.DELETED_STATE.equalsIgnoreCase(entity.getData().getStatus().getState())) {
					FabricWorkspaceVO updatedVO = assembler.toVo(entity);
					vos.add(updatedVO);
				}
			}
		}

		List<FabricWorkspaceVO> paginatedVOs = new ArrayList<>();
		int totalCount = 0;
		
		if (vos != null && !vos.isEmpty()) {
			totalCount = vos.size();
			int startIndex = offset;
			int endIndex = Math.min(offset + limit, totalCount);
			
			if (startIndex < totalCount) {
				paginatedVOs = vos.subList(startIndex, endIndex);
			}
		}
		
		collectionVO.setRecords(paginatedVOs);
		collectionVO.setTotalCount(totalCount);
		
		return collectionVO;
	}

	private void updateFabricWorkspaceCapacity(FabricWorkspaceVO workspaceVO, CapacityVO capacityVO){
		if(capacityVO == null){
			capacityVO = new CapacityVO();
		}
		String projectId = workspaceVO.getProjectId();
		capacityVO.setId(fabricCapacityId);
		capacityVO.setName(fabricCapacityName);
		capacityVO.setRegion(capacityRegion);
		capacityVO.setSku(capacitySku);
		capacityVO.setState(capacityState);
		if(projectId!=null && !"".equalsIgnoreCase(projectId)) {
			ADAProjectsNsql projectEntity = adaProjectsRepo.findByProjectId(projectId);
			if(projectEntity!=null && projectEntity.getData()!=null && projectEntity.getData().getCapacity()!=null) {
				capacityVO.setId(projectEntity.getData().getCapacity().getId());
				capacityVO.setName(projectEntity.getData().getCapacity().getName());
				capacityVO.setRegion(projectEntity.getData().getCapacity().getRegion());
				capacityVO.setSku(projectEntity.getData().getCapacity().getSku());
				capacityVO.setState(projectEntity.getData().getCapacity().getState());
			}
		} 
		workspaceVO.setCapacity(capacityVO);
	}

}

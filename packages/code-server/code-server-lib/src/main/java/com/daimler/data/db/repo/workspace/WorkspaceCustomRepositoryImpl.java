/* LICENSE START
 * 
 * MIT License
 * 
 * Copyright (c) 2019 Daimler TSS GmbH
 * 
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 * 
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 * 
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 * 
 * LICENSE END 
 */

package com.daimler.data.db.repo.workspace;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;

import javax.persistence.PersistenceException;
import javax.persistence.Query;
import javax.persistence.TypedQuery;
import javax.persistence.criteria.CriteriaBuilder;
import javax.persistence.criteria.CriteriaQuery;
import javax.persistence.criteria.Expression;
import javax.persistence.criteria.Predicate;
import javax.persistence.criteria.Root;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.daimler.data.controller.exceptions.GenericMessage;
import com.daimler.data.controller.exceptions.MessageDescription;
import com.daimler.data.db.entities.CodeServerWorkspaceNsql;
import com.daimler.data.db.json.CodeServerBuildDetails;
import com.daimler.data.db.json.CodeServerDeploymentDetails;
import com.daimler.data.db.json.CodeServerLeanGovernanceFeilds;
import com.daimler.data.db.json.CodespaceSecurityConfig;
import com.daimler.data.db.json.DeploymentAudit;
import com.daimler.data.db.json.UserInfo;
import com.daimler.data.db.repo.common.CommonDataRepositoryImpl;
import com.daimler.data.dto.CodespaceResourceExemptionDto;
import com.daimler.data.dto.CodespaceSecurityConfigDto;
import com.daimler.data.dto.GitRunIdDetailsDto;
import com.daimler.data.dto.workspace.CodeServerWorkspaceValidateVO;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;

@Repository
@Slf4j
public class WorkspaceCustomRepositoryImpl extends CommonDataRepositoryImpl<CodeServerWorkspaceNsql, String>
		implements WorkspaceCustomRepository {

	@Override
	public List<CodeServerWorkspaceNsql> findAll(){
		CriteriaBuilder cb = em.getCriteriaBuilder();
		CriteriaQuery<CodeServerWorkspaceNsql> cq = cb.createQuery(CodeServerWorkspaceNsql.class);
		Root<CodeServerWorkspaceNsql> root = cq.from(entityClass);
		CriteriaQuery<CodeServerWorkspaceNsql> getAll = cq.select(root);
		Predicate p1 = cb.notEqual(cb.lower(
				cb.function("jsonb_extract_path_text", String.class, root.get("data"), cb.literal("status"))),
				"DELETED".toLowerCase());
		Predicate pMain = cb.and(p1);
		cq.where(pMain);		
		cq.orderBy(cb.asc(cb.function("jsonb_extract_path_text", String.class, root.get("data"), cb.literal("projectDetails"), cb.literal("projectName"))));
		TypedQuery<CodeServerWorkspaceNsql> getAllQuery = em.createQuery(getAll);
		return getAllQuery.getResultList();		
	} 

	@Override
	public List<CodeServerWorkspaceNsql> findDeploymentReconciliationWorkspaces() {
		String query = """
				SELECT *
				FROM workspace_nsql
				WHERE lower(jsonb_extract_path_text(data, 'status')) <> 'deleted'
				  AND (
					jsonb_extract_path_text(data, 'projectDetails', 'intDeploymentDetails', 'lastDeploymentStatus')
						IN (:deployRequested, :restartRequested)
					OR jsonb_extract_path_text(data, 'projectDetails', 'prodDeploymentDetails', 'lastDeploymentStatus')
						IN (:deployRequested, :restartRequested)
					OR jsonb_extract_path_text(data, 'projectDetails', 'lastBuildOrDeployedStatus') = :restartRequested
					OR (
						jsonb_extract_path_text(data, 'projectDetails', 'intDeploymentDetails', 'lastDeploymentStatus')
							= :deploymentFailed
						AND (
							jsonb_extract_path_text(data, 'projectDetails', 'intDeploymentDetails', 'lastDeployedBy') IS NULL
							OR jsonb_extract_path_text(data, 'projectDetails', 'intDeploymentDetails', 'lastDeployedOn') IS NULL
						)
					)
					OR (
						jsonb_extract_path_text(data, 'projectDetails', 'prodDeploymentDetails', 'lastDeploymentStatus')
							= :deploymentFailed
						AND (
							jsonb_extract_path_text(data, 'projectDetails', 'prodDeploymentDetails', 'lastDeployedBy') IS NULL
							OR jsonb_extract_path_text(data, 'projectDetails', 'prodDeploymentDetails', 'lastDeployedOn') IS NULL
						)
					)
				  )
				""";
		Query reconciliationQuery = em.createNativeQuery(query, CodeServerWorkspaceNsql.class);
		reconciliationQuery.setParameter("deployRequested", "DEPLOY_REQUESTED");
		reconciliationQuery.setParameter("deploymentFailed", "DEPLOYMENT_FAILED");
		reconciliationQuery.setParameter("restartRequested", "RESTART_REQUESTED");
		return reconciliationQuery.getResultList();
	}

	@Override
	public List<CodeServerWorkspaceNsql> findAll(String userId, int limit, int offset) {
		CriteriaBuilder cb = em.getCriteriaBuilder();
		CriteriaQuery<CodeServerWorkspaceNsql> cq = cb.createQuery(CodeServerWorkspaceNsql.class);
		Root<CodeServerWorkspaceNsql> root = cq.from(entityClass);
		CriteriaQuery<CodeServerWorkspaceNsql> getAll = cq.select(root);
		Predicate p1 = cb.equal(cb.lower(
				cb.function("jsonb_extract_path_text", String.class, root.get("data"), cb.literal("workspaceOwner"), cb.literal("id"))),
				userId.toLowerCase());
		Predicate p2 = cb.notEqual(cb.lower(
				cb.function("jsonb_extract_path_text", String.class, root.get("data"), cb.literal("status"))),
				"DELETED".toLowerCase());
		Predicate p3 = cb.equal(cb.lower(
				cb.function("jsonb_extract_path_text", String.class, root.get("data"), cb.literal("activeInGroup"))),
				"FALSE".toLowerCase());		
		Predicate pMain = cb.and(p1,p2,p3);
		cq.where(pMain);		
		cq.orderBy(cb.asc(cb.function("jsonb_extract_path_text", String.class, root.get("data"), cb.literal("projectDetails"), cb.literal("projectName"))));
		TypedQuery<CodeServerWorkspaceNsql> getAllQuery = em.createQuery(getAll);
		if (offset >= 0)
			getAllQuery.setFirstResult(offset);
		if (limit > 0)
			getAllQuery.setMaxResults(limit);
		return getAllQuery.getResultList();
	}

	@Override
	public Integer getCount(String userId) {
		CriteriaBuilder cb = em.getCriteriaBuilder();
		CriteriaQuery<Long> cq = cb.createQuery(Long.class);
		Root<CodeServerWorkspaceNsql> root = cq.from(CodeServerWorkspaceNsql.class);
		CriteriaQuery<Long> getAll = cq.select(cb.count(root));
		Predicate p1 = cb.equal(cb.lower(
				cb.function("jsonb_extract_path_text", String.class, root.get("data"), cb.literal("workspaceOwner"), cb.literal("id"))),
				userId.toLowerCase());
		Predicate p2 = cb.notEqual(cb.lower(
				cb.function("jsonb_extract_path_text", String.class, root.get("data"), cb.literal("status"))),
				"DELETED".toLowerCase());
		Predicate p3 = cb.equal(cb.lower(
				cb.function("jsonb_extract_path_text", String.class, root.get("data"), cb.literal("activeInGroup"))),
				"FALSE".toLowerCase());		
		Predicate pMain = cb.and(p1,p2,p3);
		cq.where(pMain);
		TypedQuery<Long> getAllQuery = em.createQuery(getAll);
		Long count = getAllQuery.getSingleResult();
		return Integer.valueOf(count.intValue());
	}

	@Override
	public CodeServerWorkspaceNsql findbyProjectName(String userId, String projectName) {
		CriteriaBuilder cb = em.getCriteriaBuilder();
		CriteriaQuery<CodeServerWorkspaceNsql> cq = cb.createQuery(CodeServerWorkspaceNsql.class);
		Root<CodeServerWorkspaceNsql> root = cq.from(entityClass);
		CriteriaQuery<CodeServerWorkspaceNsql> byName = cq.select(root);
		Predicate con1 = cb.equal(cb.lower(
				cb.function("jsonb_extract_path_text", String.class, root.get("data"), cb.literal("projectDetails"), cb.literal("projectName"))),
				projectName.toLowerCase());
		Predicate con2 = cb.equal(cb.lower(
				cb.function("jsonb_extract_path_text", String.class, root.get("data"), cb.literal("workspaceOwner"), cb.literal("id"))),
				userId.toLowerCase());
		Predicate con3 = cb.notEqual(cb.lower(
				cb.function("jsonb_extract_path_text", String.class, root.get("data"), cb.literal("status"))),
				"DELETED".toLowerCase());
		Predicate pMain = cb.and(con1, con2, con3);
		cq.where(pMain);
		TypedQuery<CodeServerWorkspaceNsql> byNameQuery = em.createQuery(byName);
		List<CodeServerWorkspaceNsql> entities = byNameQuery.getResultList();
		if (entities != null && entities.size() > 0)
			return entities.get(0);
		else
			return null;
	}
	
	@Override
	public CodeServerWorkspaceNsql findbyProjectName(String projectName) {
		CriteriaBuilder cb = em.getCriteriaBuilder();
		CriteriaQuery<CodeServerWorkspaceNsql> cq = cb.createQuery(CodeServerWorkspaceNsql.class);
		Root<CodeServerWorkspaceNsql> root = cq.from(entityClass);
		CriteriaQuery<CodeServerWorkspaceNsql> byName = cq.select(root);
		Predicate con1 = cb.equal(cb.lower(
				cb.function("jsonb_extract_path_text", String.class, root.get("data"), cb.literal("projectDetails"), cb.literal("projectName"))),
				projectName.toLowerCase());
		Predicate con3 = cb.notEqual(cb.lower(
				cb.function("jsonb_extract_path_text", String.class, root.get("data"), cb.literal("status"))),
				"DELETED".toLowerCase());
		Predicate pMain = cb.and(con1, con3);
		cq.where(pMain);
		TypedQuery<CodeServerWorkspaceNsql> byNameQuery = em.createQuery(byName);
		List<CodeServerWorkspaceNsql> entities = byNameQuery.getResultList();
		if (entities != null && entities.size() > 0)
			return entities.get(0);
		else
			return null;
	}

	@Override
	public List<CodeServerWorkspaceNsql> findAllByRepoName(String repoName) {
		String normalizedRepoName = normalizeRepoName(repoName);
		String rawRepoName = repoName.trim().toLowerCase();

		List<CodeServerWorkspaceNsql> exactResults = findByRepoName(rawRepoName, normalizedRepoName, false);
		if (!exactResults.isEmpty()) {
			return exactResults;
		}

		return findByRepoName(rawRepoName, normalizedRepoName, true);
	}

	private List<CodeServerWorkspaceNsql> findByRepoName(String rawRepoName, String normalizedRepoName, boolean useContains) {
		CriteriaBuilder cb = em.getCriteriaBuilder();
		CriteriaQuery<CodeServerWorkspaceNsql> cq = cb.createQuery(CodeServerWorkspaceNsql.class);
		Root<CodeServerWorkspaceNsql> root = cq.from(entityClass);
		CriteriaQuery<CodeServerWorkspaceNsql> byName = cq.select(root);

		Expression<String> storedRepoName = cb.function(
				"jsonb_extract_path_text", String.class, root.get("data"),
				cb.literal("projectDetails"), cb.literal("gitRepoName"));

		// strip everything up to the last '/' then strip a trailing '.git'
		Expression<String> strippedPath = cb.function(
				"regexp_replace", String.class, storedRepoName,
				cb.literal("^.*/"), cb.literal(""));
		Expression<String> normalizedStoredRepoName = cb.lower(cb.function(
				"regexp_replace", String.class, strippedPath,
				cb.literal("\\.git$"), cb.literal("")));

		Expression<String> lowerRawRepoName = cb.lower(storedRepoName);

		Predicate con1;
		if (useContains) {
			con1 = cb.or(
					cb.like(lowerRawRepoName, "%" + rawRepoName + "%"),
					cb.like(normalizedStoredRepoName, "%" + normalizedRepoName + "%"));
		} else {
			con1 = cb.or(
					cb.equal(lowerRawRepoName, rawRepoName),
					cb.equal(normalizedStoredRepoName, normalizedRepoName));
		}

		Predicate con3 = cb.notEqual(cb.lower(
				cb.function("jsonb_extract_path_text", String.class, root.get("data"), cb.literal("status"))),
				"DELETED".toLowerCase());

		Predicate pMain = cb.and(con1, con3);
		cq.where(pMain);

		TypedQuery<CodeServerWorkspaceNsql> byNameQuery = em.createQuery(byName);
		List<CodeServerWorkspaceNsql> entities = byNameQuery.getResultList();
		return entities != null ? entities : new ArrayList<>();
	}

	@Override 
	public List<CodeServerWorkspaceNsql> findAllByWebhookId(String webhookId){
		CriteriaBuilder cb = em.getCriteriaBuilder();
		CriteriaQuery<CodeServerWorkspaceNsql> cq = cb.createQuery(CodeServerWorkspaceNsql.class);
		Root<CodeServerWorkspaceNsql> root = cq.from(entityClass);
		CriteriaQuery<CodeServerWorkspaceNsql> byName = cq.select(root);
		Predicate con1 = cb.equal(cb.lower(
				cb.function("jsonb_extract_path_text", String.class, root.get("data"), cb.literal("projectDetails"), cb.literal("webHookId"))),
				webhookId.toLowerCase());
		Predicate con3 = cb.notEqual(cb.lower(
				cb.function("jsonb_extract_path_text", String.class, root.get("data"), cb.literal("status"))),
				"DELETED".toLowerCase());
		Predicate pMain = cb.and(con1, con3);
		cq.where(pMain);
		TypedQuery<CodeServerWorkspaceNsql> byNameQuery = em.createQuery(byName);
		List<CodeServerWorkspaceNsql> entities = byNameQuery.getResultList();
		if (entities != null && entities.size() > 0)
			return entities;
		else
			return null;
	}
	
	
	@Override
	public CodeServerWorkspaceNsql findbyUniqueLiteral(String userId, String uniqueLiteral, String value) {
		CriteriaBuilder cb = em.getCriteriaBuilder();
		CriteriaQuery<CodeServerWorkspaceNsql> cq = cb.createQuery(CodeServerWorkspaceNsql.class);
		Root<CodeServerWorkspaceNsql> root = cq.from(entityClass);
		CriteriaQuery<CodeServerWorkspaceNsql> byName = cq.select(root);
		Predicate con1 = cb.equal(cb.lower(
				cb.function("jsonb_extract_path_text", String.class, root.get("data"), cb.literal(uniqueLiteral))),
				value.toLowerCase());
		Predicate con2 = cb.equal(cb.lower(
				cb.function("jsonb_extract_path_text", String.class, root.get("data"), cb.literal("workspaceOwner"), cb.literal("id"))),
				userId.toLowerCase());
		Predicate con3 = cb.notEqual(cb.lower(
				cb.function("jsonb_extract_path_text", String.class, root.get("data"), cb.literal("status"))),
				"DELETED".toLowerCase());
		Predicate pMain = cb.and(con1, con2, con3);
		cq.where(pMain);
		TypedQuery<CodeServerWorkspaceNsql> byNameQuery = em.createQuery(byName);
		List<CodeServerWorkspaceNsql> entities = byNameQuery.getResultList();
		if (entities != null && entities.size() > 0)
			return entities.get(0);
		else
			return null;
	}

	@Override
	public CodeServerWorkspaceNsql findById(String userId, String id) {
		CriteriaBuilder cb = em.getCriteriaBuilder();
		CriteriaQuery<CodeServerWorkspaceNsql> cq = cb.createQuery(CodeServerWorkspaceNsql.class);
		Root<CodeServerWorkspaceNsql> root = cq.from(entityClass);
		CriteriaQuery<CodeServerWorkspaceNsql> byName = cq.select(root);
		Predicate con1 = cb.equal(root.get("id"),id);
		Predicate con2 = cb.equal(cb.lower(
				cb.function("jsonb_extract_path_text", String.class, root.get("data"), cb.literal("workspaceOwner"), cb.literal("id"))),
				userId.toLowerCase());
		Predicate con3 = cb.notEqual(cb.lower(
				cb.function("jsonb_extract_path_text", String.class, root.get("data"), cb.literal("status"))),
				"DELETED".toLowerCase());
		Predicate pMain = cb.and(con1, con2, con3);
		cq.where(pMain);
		//cq.orderBy(cb.desc(cb.function("jsonb_extract_path_text", Date.class, root.get("data"), cb.literal("intiatedOn"))));
		TypedQuery<CodeServerWorkspaceNsql> byNameQuery = em.createQuery(byName);
		List<CodeServerWorkspaceNsql> entities = byNameQuery.getResultList();
		if (entities != null && entities.size() > 0)
			return entities.get(0);
		else
			return null;
	}

	
	@Override
	public List<Object[]> getWorkspaceIdsForProjectMembers(String projectName, String projectOwnerId){
		List<Object[]> records = new ArrayList<>();
		
		String getQuery = "select jsonb_extract_path_text(data,'workspaceId') as wsid,"
				+ "jsonb_extract_path_text(data,'workspaceOwner','id') as userid from workspace_nsql "
				+ "where lower(jsonb_extract_path_text(data,'projectDetails','projectName'))"
				+ "= lower(:projectName) and lower(jsonb_extract_path_text(data,'status')) <> 'deleted'"
				+ "and lower(jsonb_extract_path_text(data,'projectDetails','projectOwner','id'))" + "= '" + projectOwnerId.toLowerCase() + "' ";
		try {
			Query q = em.createNativeQuery(getQuery);
			q.setParameter("projectName", projectName);
			records = q.getResultList();
			if(records!=null && !records.isEmpty()) {
				log.info("Found {} workspaces in project {} which are not in deleted state", records.size(), projectName);
			}
		}catch(Exception e) {
			log.error("Failed to query workspaces under project {} , which are not in deleted state", projectName);
		}
		return records;
	}

	@Override
	public String getWorkspaceTechnicalId(String userId, String projectName) {
		String id = "";
		String getQuery = "select id "
				+ " from workspace_nsql "
				+ " where lower(jsonb_extract_path_text(data,'projectDetails','projectName'))" + "= lower(:projectName) and lower(jsonb_extract_path_text(data,'workspaceOwner','id')) = '" + userId.toLowerCase() + "'"
				+ " and lower(jsonb_extract_path_text(data,'status')) <> 'deleted'";
		try {
			Query q = em.createNativeQuery(getQuery);
			q.setParameter("projectName", projectName);
			id = (String) q.getSingleResult();
			if (id != null && !id.isEmpty()) {
				log.info("Found {} workspaces in project {} which are not in deleted state", id, projectName);
			}
		} catch (Exception e) {
			log.error("Failed to query workspaces under project {} , which are not in deleted state", projectName);
		}
		return id;
	}


	@Override
	@Transactional
	public GenericMessage updateRecipeDetails(CodeServerWorkspaceNsql codeServerWorkspaceNsql){
		GenericMessage updateResponse = new GenericMessage();
		updateResponse.setSuccess("FAILED");
		String updateQuery ="UPDATE public.workspace_nsql SET data = jsonb_set(data, '{projectDetails,recipeDetails,recipeName}', '\""
		+codeServerWorkspaceNsql.getData().getProjectDetails().getRecipeDetails().getRecipeName() +"\"') WHERE jsonb_extract_path_text(data, 'workspaceId') = '"
		+ codeServerWorkspaceNsql.getData().getWorkspaceId()+"'";
		try {
			Query q = em.createNativeQuery(updateQuery);
			q.executeUpdate();
			updateResponse.setSuccess("SUCCESS");
			updateResponse.setErrors(new ArrayList<>());
			updateResponse.setWarnings(new ArrayList<>());
			log.info("migration recipe updated successfully ", codeServerWorkspaceNsql.getData().getWorkspaceId());
		} catch (Exception e) {
			log.error("Exception occured while migrating recipe Name for workspace {} with exception {}",codeServerWorkspaceNsql.getData().getWorkspaceId(),e);
		}
		return updateResponse;
	}

	@Override
	public GenericMessage updateProjectOwnerDetails(String projectName, UserInfo updatedProjectOwnerDetails) {
		GenericMessage updateResponse = new GenericMessage();
		updateResponse.setSuccess("FAILED");
		List<MessageDescription> errors = new ArrayList<>();
		List<MessageDescription> warnings = new ArrayList<>();

		String updateQuery = "update workspace_nsql\r\n"
				+ "set data = jsonb_set(data, '{projectDetails,projectOwner}', \r\n"
				+ " '{\"id\": " + addQuotes(updatedProjectOwnerDetails.getId()) + ","
				+ " \"email\": " + addQuotes(updatedProjectOwnerDetails.getEmail()) + ","
				+ " \"lastName\": " + addQuotes(updatedProjectOwnerDetails.getLastName()) + ","
				+ " \"firstName\": " + addQuotes(updatedProjectOwnerDetails.getFirstName()) + ","
				+ " \"department\": " + addQuotes(updatedProjectOwnerDetails.getDepartment()) + ","
				+ " \"gitUserName\": " + addQuotes(updatedProjectOwnerDetails.getGitUserName()) + ","
				+ " \"mobileNumber\": " + addQuotes(updatedProjectOwnerDetails.getMobileNumber()) + "}' )\n" + "\\:" + "\\:" + "jsonb \n"
				+ "where lower(data->'projectDetails'->>'projectName') = lower(:projectName)" + " and lower(jsonb_extract_path_text(data,'status')) <> 'deleted'";
		try {
			Query q = em.createNativeQuery(updateQuery);
			q.setParameter("projectName", projectName);
			q.executeUpdate();
			updateResponse.setSuccess("SUCCESS");
			updateResponse.setErrors(new ArrayList<>());
			updateResponse.setWarnings(new ArrayList<>());
			log.info("collaborator details updated successfully for project {} ", projectName);
		} catch (Exception e) {
			MessageDescription errMsg = new MessageDescription("Failed while updating the collaborator details.");
			errors.add(errMsg);
			log.error("projectCollaborators details Failed while updating the collaborator with Exception {} ", e.getMessage());
		}
		return updateResponse;
	}

		@Override
	public GenericMessage updateCollaboratorDetails(String projectName, UserInfo updatedcollaborators, boolean removeUser) {
		GenericMessage updateResponse = new GenericMessage();
		updateResponse.setSuccess("FAILED");
		List<MessageDescription> errors = new ArrayList<>();
		List<MessageDescription> warnings = new ArrayList<>();
		if (updatedcollaborators != null) {
			String updateQuery = "";
			if (removeUser) {
				updateQuery = "update workspace_nsql\r\n"
						+ "set data = jsonb_set(data,'{projectDetails, projectCollaborators}', \r\n"
						+ "case when (select count(x) from jsonb_array_elements(data->'projectDetails'->'projectCollaborators')"
						+ " x where x->>'id' != " + "'" + updatedcollaborators.getId() + "'" + ") = 0 "
						+ "then '[]' "
						+ "else (select jsonb_agg(x) from jsonb_array_elements(data->'projectDetails'->'projectCollaborators')"
						+ " x where x->>'id' != " + "'" + updatedcollaborators.getId() + "'" + ") "
						+ "end )"
						+ "where lower(data->'projectDetails'->>'projectName') = lower(:projectName)" + " and lower(jsonb_extract_path_text(data,'status')) <> 'deleted'";
			} else {
				updateQuery = "update workspace_nsql\r\n"
						+ "set data = jsonb_set(data,'{projectDetails, projectCollaborators}', \r\n"
						+ "COALESCE(jsonb_extract_path_text(data, 'projectDetails','projectCollaborators'), '[]')" + "\\:" + "\\:" + "jsonb || \n"
						+ " '{\"id\": " + addQuotes(updatedcollaborators.getId()) + ","
						+ " \"email\": " + addQuotes(updatedcollaborators.getEmail()) + ","
						+ " \"lastName\": " + addQuotes(updatedcollaborators.getLastName()) + ","
						+ " \"firstName\": " + addQuotes(updatedcollaborators.getFirstName()) + ","
						+ " \"department\": " + addQuotes(updatedcollaborators.getDepartment()) + ","
						+ " \"gitUserName\": " + addQuotes(updatedcollaborators.getGitUserName()) + ","
						+ " \"isAdmin\": " + updatedcollaborators.getIsAdmin()+ ","
						+ " \"isApprover\": " + updatedcollaborators.getIsApprover()+ ","
						+ " \"mobileNumber\": " + addQuotes(updatedcollaborators.getMobileNumber()) + "}' )\n"
						+ "where lower(data->'projectDetails'->>'projectName') = lower(:projectName)" + " and lower(jsonb_extract_path_text(data,'status')) <> 'deleted'";
			}
			try {
				Query q = em.createNativeQuery(updateQuery);
				q.setParameter("projectName", projectName);
				q.executeUpdate();
				updateResponse.setSuccess("SUCCESS");
				updateResponse.setErrors(new ArrayList<>());
				updateResponse.setWarnings(new ArrayList<>());
				log.info("collaborator details updated successfully for project {} ", projectName);
			} catch (Exception e) {
				MessageDescription errMsg = new MessageDescription("Failed while updating the collaborator details.");
				errors.add(errMsg);
				log.error("projectCollaborators details Failed while updating the collaborator with Exception {} ", e.getMessage());
			}
		}
		return updateResponse;
	}

	@Transactional
	@Override
	public GenericMessage updateDeploymentDetails(String projectName, String environment, CodeServerDeploymentDetails deploymentDetails,String lastBuildOrDeployStatus) {
		log.info("{} - starting DB update.",projectName);
		GenericMessage updateResponse = new GenericMessage();
		updateResponse.setSuccess("FAILED");
		List<MessageDescription> errors = new ArrayList<>();
		List<MessageDescription> warnings = new ArrayList<>();
		try {
			Date deployedOn = deploymentDetails.getLastDeployedOn();
			String longdate = null;
			String  envString = "intDeploymentDetails";
			if(deployedOn!=null)
				longdate = String.valueOf(deployedOn.getTime()) ;
			else {
				// Preserve existing lastDeployedOn from DB when caller doesn't set it.
				// This prevents race conditions where concurrent callers overwrite
				// a previously-stored timestamp with null during full-object replacement.
				try {
					String readEnv = "int".equalsIgnoreCase(environment) ? "intDeploymentDetails" : "prodDeploymentDetails";
					Query readQuery = em.createNativeQuery(
						"SELECT data->'projectDetails'->'" + readEnv + "'->>'lastDeployedOn' FROM workspace_nsql WHERE lower(data->'projectDetails'->>'projectName') = lower(:projectName)");
					readQuery.setParameter("projectName", projectName);
					Object existingValue = readQuery.getSingleResult();
					if (existingValue != null && !existingValue.toString().isEmpty() && !"null".equals(existingValue.toString())) {
						longdate = existingValue.toString();
						log.debug("{} - preserving existing lastDeployedOn={} from DB", projectName, longdate);
					}
				} catch (Exception e) {
					log.warn("{} - could not read existing lastDeployedOn: {}", projectName, e.getMessage());
				}
			}
				if(!"int".equalsIgnoreCase(environment)){
					envString = "prodDeploymentDetails";
				}
				String selectedAliceRolesJson = (deploymentDetails.getSelectedAliceRoles() != null ? deploymentDetails.getSelectedAliceRoles().stream()
					.map(role -> "\"" + role + "\"")
					.collect(Collectors.joining(",", "[", "]"))
					: "[]");
				UserInfo lastDeployedBy = deploymentDetails.getLastDeployedBy();
				String lastDeployedByJson = lastDeployedBy == null ? "null"
						: "{\"id\": " + addQuotes(lastDeployedBy.getId()) + ","
						+ " \"email\": " + addQuotes(lastDeployedBy.getEmail()) + ","
						+ " \"lastName\": " + addQuotes(lastDeployedBy.getLastName()) + ","
						+ " \"firstName\": " + addQuotes(lastDeployedBy.getFirstName()) + ","
						+ " \"department\": " + addQuotes(lastDeployedBy.getDepartment()) + ","
						+ " \"gitUserName\": " + addQuotes(lastDeployedBy.getGitUserName()) + ","
						+ " \"mobileNumber\": " + addQuotes(lastDeployedBy.getMobileNumber()) + "}";
				String updateQuery = "update workspace_nsql " +
					"set data = jsonb_set(jsonb_set(jsonb_set(jsonb_set(data,'{projectDetails," + envString + "}', " +
					"'{\"deploymentUrl\": " + addQuotes(deploymentDetails.getDeploymentUrl()) + "," +
					" \"lastDeployedBy\": " + lastDeployedByJson + "," +
					" \"lastDeployedOn\":" + longdate + "," +
					" \"secureWithIAMRequired\": " + deploymentDetails.getSecureWithIAMRequired() + "," +
					// " \"technicalUserDetailsForIAMLogin\": " + addQuotes(deploymentDetails.getTechnicalUserDetailsForIAMLogin()) + "," +
					" \"lastDeployedBranch\": " + addQuotes(deploymentDetails.getLastDeployedBranch()) + "," +
					" \"gitjobRunID\": " + addQuotes(deploymentDetails.getGitjobRunID()) + "," +
					" \"oneApiVersionShortName\": " + addQuotes(deploymentDetails.getOneApiVersionShortName()) + "," +
					" \"isSecuredWithCookie\": " + deploymentDetails.getIsSecuredWithCookie() + "," +
					" \"deploymentType\": " + (deploymentDetails.getDeploymentType() != null ? addQuotes(String.valueOf(deploymentDetails.getDeploymentType())) : "null") + "," +
					" \"clientId\": " + addQuotes(deploymentDetails.getClientId()) + "," +
					" \"redirectUri\": " + addQuotes(deploymentDetails.getRedirectUri()) + "," +
					" \"ignorePaths\": " + addQuotes(deploymentDetails.getIgnorePaths()) + "," +
					" \"scope\": " + addQuotes(deploymentDetails.getScope()) + "," +
					" \"ssoType\": " + (deploymentDetails.getSsoType() != null ? addQuotes(String.valueOf(deploymentDetails.getSsoType())) : "null") + "," +
					" \"secureWithDnaRequired\": " + deploymentDetails.getSecureWithDnaRequired() + "," +
					" \"aliceRoleEnabled\": " + deploymentDetails.getAliceRoleEnabled() + "," +
					" \"entitlementPrefixEnabled\": " + deploymentDetails.getEntitlementPrefixEnabled() + "," +
					" \"selectedAliceRoles\": " + selectedAliceRolesJson + "," +
					" \"scopedCookiePath\": " + deploymentDetails.getScopedCookiePath() + "," +
					" \"lastDeployedVersion\": " + addQuotes(deploymentDetails.getLastDeployedVersion()) + "," +
					// " \"lastDeploymentStatus\": " + addQuotes(deploymentDetails.getLastDeploymentStatus()) +"}'),\r\n" +
					" \"lastDeploymentStatus\": " + addQuotes(deploymentDetails.getLastDeploymentStatus()) + "," +
					" \"lastDeploymentError\": " + addQuotes(deploymentDetails.getLastDeploymentError()) +"}'),\r\n" +
					"'{projectDetails,lastBuildOrDeployedOn}', '" + longdate + "'),\r\n" +
					"'{projectDetails,lastBuildOrDeployedEnv}', '" + addQuotes(environment) + "'),\r\n" +
					"'{projectDetails,lastBuildOrDeployedStatus}', '" + addQuotes(lastBuildOrDeployStatus) + "')\r\n"  ;

				// List<DeploymentAudit> deploymentAuditLogs = deploymentDetails.getDeploymentAuditLogs();
				// updateQuery += ", \"deploymentAuditLogs\" : ";
				// if (deploymentAuditLogs != null && !deploymentAuditLogs.isEmpty()) {
				// 	// Iterate over each DeploymentAudit object and add it to the JSON array
				// 	updateQuery += "[";
				// 	for (int i = 0; i < deploymentAuditLogs.size(); i++) {
				// 		DeploymentAudit auditLog = deploymentAuditLogs.get(i);
				// 		updateQuery += "{" +
				// 			" \"triggeredBy\": " + addQuotes(auditLog.getTriggeredBy()) + "," +
				// 			" \"triggeredOn\": " + addQuotes(String.valueOf(auditLog.getTriggeredOn().getTime())) + "," +
				// 			" \"deploymentStatus\": " + addQuotes(auditLog.getDeploymentStatus()) + "," +
				// 			" \"deployedOn\": " + (auditLog.getDeployedOn() != null ? addQuotes(String.valueOf(auditLog.getDeployedOn().getTime())) : "null") + "," +
				// 			" \"commitId\": " + (auditLog.getCommitId() != null ? addQuotes(String.valueOf(auditLog.getCommitId())) : "null") + "," +
				// 			" \"approvedBy\": " + (auditLog.getApprovedBy() != null ? addQuotes(String.valueOf(auditLog.getApprovedBy())) : "null") + "," +
				// 			" \"branch\": " + addQuotes(auditLog.getBranch()) + "}";
				// 		if(i+1 < deploymentAuditLogs.size()) {
				// 			updateQuery += ",";
				// 		}
				// 	}
				// 	updateQuery += "]";
				// }else {
				// 	updateQuery +=  " []";
				// }
				// updateQuery += "}')\r\n";
				updateQuery += "where lower(data->'projectDetails'->>'projectName') = lower(:projectName)";

				Query q = em.createNativeQuery(updateQuery);
				q.setParameter("projectName", projectName);
				log.info("{} - execute update",projectName);
				q.executeUpdate();
				Date now = new Date();
				log.info("{} - execute update completed at time {}",projectName, now);
				updateResponse.setSuccess("SUCCESS");
				updateResponse.setErrors(new ArrayList<>());
				updateResponse.setWarnings(new ArrayList<>());
				log.info("{} - deployment details updated successfully for project ", projectName);
		}catch(Exception e) {
			MessageDescription errMsg = new MessageDescription("Failed while updating deployment details.");
			errors.add(errMsg);
			log.error("failed to update deployment details for project {} and environment {} , branch {} ",
					projectName, environment,
					deploymentDetails != null ? deploymentDetails.getLastDeployedBranch() : null, e);
		}
		return updateResponse;
	}

	@Transactional
	@Override
	public GenericMessage updateReconciledDeploymentStatus(String projectName, String environment,
			CodeServerDeploymentDetails deploymentDetails, String lastBuildOrDeployStatus) {
		DeploymentStatusFields fields = DeploymentStatusFields.reconciled(
				deploymentDetails, lastBuildOrDeployStatus, environment);
		return updateDeploymentStatusFields(projectName, environment, fields);
	}

	@Transactional
	@Override
	public GenericMessage updateDeploymentGitJobRunId(String projectName, String environment, String gitjobRunID) {
		DeploymentStatusFields fields = new DeploymentStatusFields();
		fields.gitjobRunID = gitjobRunID;
		return updateDeploymentStatusFields(projectName, environment, fields);
	}

	@Transactional
	@Override
	public GenericMessage updateCancelledDeploymentStatus(String projectName, String environment,
			String lastDeploymentStatus, String lastDeploymentError, Date lastDeployedOn) {
		DeploymentStatusFields fields = new DeploymentStatusFields();
		fields.lastDeploymentStatus = lastDeploymentStatus;
		fields.lastDeploymentError = lastDeploymentError;
		fields.errorUpdate = ErrorUpdate.SET;
		fields.lastDeployedOn = lastDeployedOn;
		fields.lastBuildOrDeployedStatus = lastDeploymentStatus;
		fields.lastBuildOrDeployedEnv = environment;
		fields.lastBuildOrDeployedOn = lastDeployedOn;
		fields.crashLoopUpdate = CrashLoopUpdate.CLEAR;
		return updateDeploymentStatusFields(projectName, environment, fields);
	}

	@Transactional
	@Override
	public GenericMessage updateDeploymentCrashLoopStatus(String projectName, String environment,
			Boolean newPodCrashLooping, String crashLoopReason) {
		DeploymentStatusFields fields = new DeploymentStatusFields();
		if (Boolean.TRUE.equals(newPodCrashLooping)) {
			fields.crashLooping = true;
			fields.crashLoopReason = crashLoopReason;
			fields.crashLoopUpdate = CrashLoopUpdate.SET;
		} else {
			fields.crashLoopUpdate = CrashLoopUpdate.CLEAR;
		}
		return updateDeploymentStatusFields(projectName, environment, fields);
	}

	private GenericMessage updateDeploymentStatusFields(String projectName, String environment,
			DeploymentStatusFields fields) {
		GenericMessage updateResponse = new GenericMessage();
		updateResponse.setSuccess("FAILED");
		List<MessageDescription> errors = new ArrayList<>();
		List<MessageDescription> warnings = new ArrayList<>();
		String environmentJsonbName = "int".equalsIgnoreCase(environment)
				? "intDeploymentDetails" : "prodDeploymentDetails";
		String updateExpression = "data";
		String deployedByJson = null;

		try {
			if (fields.lastDeployedBy != null) {
				deployedByJson = new ObjectMapper().writeValueAsString(fields.lastDeployedBy);
			}

			if (fields.lastDeploymentStatus != null) {
				updateExpression = jsonbSet(updateExpression,
						"{projectDetails," + environmentJsonbName + ",lastDeploymentStatus}",
						"to_jsonb(CAST(:lastDeploymentStatus AS text))");
			}
			if (fields.errorUpdate == ErrorUpdate.SET) {
				updateExpression = jsonbSet(updateExpression,
						"{projectDetails," + environmentJsonbName + ",lastDeploymentError}",
						"to_jsonb(CAST(:lastDeploymentError AS text))");
			} else if (fields.errorUpdate == ErrorUpdate.CLEAR) {
				updateExpression = jsonbSet(updateExpression,
						"{projectDetails," + environmentJsonbName + ",lastDeploymentError}",
						"CAST('null' AS jsonb)");
			}
			if (fields.crashLoopUpdate == CrashLoopUpdate.SET) {
				updateExpression = jsonbSet(updateExpression,
						"{projectDetails," + environmentJsonbName + ",newPodCrashLooping}",
						"to_jsonb(CAST(:newPodCrashLooping AS boolean))");
				if (fields.crashLoopReason != null) {
					updateExpression = jsonbSet(updateExpression,
							"{projectDetails," + environmentJsonbName + ",crashLoopReason}",
							"to_jsonb(CAST(:crashLoopReason AS text))");
				} else {
					updateExpression = jsonbSet(updateExpression,
							"{projectDetails," + environmentJsonbName + ",crashLoopReason}",
							"CAST('null' AS jsonb)");
				}
			} else if (fields.crashLoopUpdate == CrashLoopUpdate.CLEAR) {
				updateExpression = jsonbSet(updateExpression,
						"{projectDetails," + environmentJsonbName + ",newPodCrashLooping}",
						"to_jsonb(false)");
				updateExpression = jsonbSet(updateExpression,
						"{projectDetails," + environmentJsonbName + ",crashLoopReason}",
						"CAST('null' AS jsonb)");
			}
			if (fields.lastDeployedVersion != null) {
				updateExpression = jsonbSet(updateExpression,
						"{projectDetails," + environmentJsonbName + ",lastDeployedVersion}",
						"to_jsonb(CAST(:lastDeployedVersion AS text))");
			}
			if (fields.lastDeployedBranch != null) {
				updateExpression = jsonbSet(updateExpression,
						"{projectDetails," + environmentJsonbName + ",lastDeployedBranch}",
						"to_jsonb(CAST(:lastDeployedBranch AS text))");
			}
			if (fields.lastDeployedOn != null) {
				updateExpression = jsonbSet(updateExpression,
						"{projectDetails," + environmentJsonbName + ",lastDeployedOn}",
						"to_jsonb(CAST(:lastDeployedOn AS bigint))");
			}
			if (deployedByJson != null) {
				updateExpression = jsonbSet(updateExpression,
						"{projectDetails," + environmentJsonbName + ",lastDeployedBy}",
						"CAST(:lastDeployedBy AS jsonb)");
			}
			if (fields.gitjobRunID != null) {
				updateExpression = jsonbSet(updateExpression,
						"{projectDetails," + environmentJsonbName + ",gitjobRunID}",
						"to_jsonb(CAST(:gitjobRunID AS text))");
			}
			if (fields.lastBuildOrDeployedStatus != null) {
				updateExpression = jsonbSet(updateExpression,
						"{projectDetails,lastBuildOrDeployedStatus}",
						"to_jsonb(CAST(:lastBuildOrDeployedStatus AS text))");
			}
			if (fields.lastBuildOrDeployedEnv != null) {
				updateExpression = jsonbSet(updateExpression,
						"{projectDetails,lastBuildOrDeployedEnv}",
						"to_jsonb(CAST(:lastBuildOrDeployedEnv AS text))");
			}
			if (fields.lastBuildOrDeployedOn != null) {
				updateExpression = jsonbSet(updateExpression,
						"{projectDetails,lastBuildOrDeployedOn}",
						"to_jsonb(CAST(:lastBuildOrDeployedOn AS bigint))");
			}

			String updateQuery = "UPDATE workspace_nsql SET data = " + updateExpression
					+ " WHERE data->'projectDetails'->>'projectName' = :projectName";
			log.debug("Field-level deployment status update SQL for project {}: {}", projectName, updateQuery);
			Query query = em.createNativeQuery(updateQuery);
			query.setParameter("projectName", projectName);
			if (fields.lastDeploymentStatus != null) {
				query.setParameter("lastDeploymentStatus", fields.lastDeploymentStatus);
			}
			if (fields.errorUpdate == ErrorUpdate.SET) {
				query.setParameter("lastDeploymentError", fields.lastDeploymentError);
			}
			if (fields.crashLoopUpdate == CrashLoopUpdate.SET) {
				query.setParameter("newPodCrashLooping", fields.crashLooping);
				if (fields.crashLoopReason != null) {
					query.setParameter("crashLoopReason", fields.crashLoopReason);
				}
			}
			if (fields.lastDeployedVersion != null) {
				query.setParameter("lastDeployedVersion", fields.lastDeployedVersion);
			}
			if (fields.lastDeployedBranch != null) {
				query.setParameter("lastDeployedBranch", fields.lastDeployedBranch);
			}
			if (fields.lastDeployedOn != null) {
				query.setParameter("lastDeployedOn", fields.lastDeployedOn.getTime());
			}
			if (deployedByJson != null) {
				query.setParameter("lastDeployedBy", deployedByJson);
			}
			if (fields.gitjobRunID != null) {
				query.setParameter("gitjobRunID", fields.gitjobRunID);
			}
			if (fields.lastBuildOrDeployedStatus != null) {
				query.setParameter("lastBuildOrDeployedStatus", fields.lastBuildOrDeployedStatus);
			}
			if (fields.lastBuildOrDeployedEnv != null) {
				query.setParameter("lastBuildOrDeployedEnv", fields.lastBuildOrDeployedEnv);
			}
			if (fields.lastBuildOrDeployedOn != null) {
				query.setParameter("lastBuildOrDeployedOn", fields.lastBuildOrDeployedOn.getTime());
			}

			int rows = query.executeUpdate();
			if (rows == 0) {
				log.warn("No rows updated for project {}", projectName);
				return updateResponse;
			}
			updateResponse.setSuccess("SUCCESS");
			updateResponse.setErrors(errors);
			updateResponse.setWarnings(warnings);
			log.info("Field-level deployment status updated successfully for project {}", projectName);
		} catch (JsonProcessingException e) {
			errors.add(new MessageDescription("Failed while serializing deployed-by details."));
			log.error("Failed to serialize deployed-by details for project {}", projectName, e);
			updateResponse.setErrors(errors);
			updateResponse.setWarnings(warnings);
		} catch (Exception e) {
			log.error("Failed to update deployment status fields for project {} and environment {}",
					projectName, environment, e);
			throw new IllegalStateException(e.getMessage(), e);
		}
		return updateResponse;
	}

	private enum ErrorUpdate {
		NONE, SET, CLEAR
	}

	private enum CrashLoopUpdate {
		NONE, SET, CLEAR
	}

	private static class DeploymentStatusFields {
		private String lastDeploymentStatus;
		private String lastDeploymentError;
		private ErrorUpdate errorUpdate = ErrorUpdate.NONE;
		private Boolean crashLooping;
		private String crashLoopReason;
		private CrashLoopUpdate crashLoopUpdate = CrashLoopUpdate.NONE;
		private String lastDeployedVersion;
		private String lastDeployedBranch;
		private Date lastDeployedOn;
		private UserInfo lastDeployedBy;
		private String gitjobRunID;
		private String lastBuildOrDeployedStatus;
		private String lastBuildOrDeployedEnv;
		private Date lastBuildOrDeployedOn;

		private static DeploymentStatusFields reconciled(CodeServerDeploymentDetails deploymentDetails,
				String lastBuildOrDeployStatus, String environment) {
			DeploymentStatusFields fields = new DeploymentStatusFields();
			fields.lastDeploymentStatus = deploymentDetails.getLastDeploymentStatus();
			fields.lastDeploymentError = deploymentDetails.getLastDeploymentError();
			fields.errorUpdate = deploymentDetails.getLastDeploymentError() == null
					? ErrorUpdate.CLEAR : ErrorUpdate.SET;
			fields.crashLoopUpdate = CrashLoopUpdate.CLEAR;
			fields.lastDeployedVersion = deploymentDetails.getLastDeployedVersion();
			fields.lastDeployedBranch = deploymentDetails.getLastDeployedBranch();
			fields.lastDeployedOn = deploymentDetails.getLastDeployedOn();
			fields.lastDeployedBy = deploymentDetails.getLastDeployedBy();
			fields.gitjobRunID = deploymentDetails.getGitjobRunID();
			fields.lastBuildOrDeployedStatus = lastBuildOrDeployStatus;
			fields.lastBuildOrDeployedEnv = environment;
			fields.lastBuildOrDeployedOn = deploymentDetails.getLastDeployedOn();
			return fields;
		}
	}

	private String jsonbSet(String expression, String path, String valueExpression) {
		return "jsonb_set(" + expression + ", '" + path + "', " + valueExpression + ", true)";
	}

	@Override
	public GenericMessage updateDeployedAppConfig(String projectName, String environment, boolean secureWithIAMRequired,
			String oneApiVersionShortName,
			boolean isSecuredWithCookie, String deploymentType, String clientID, String redirectUri, String ignorePaths,
			String scope, String ssoType,
			boolean secureWithDnaRequired, boolean isAliceRoleEnabled, boolean isEntitlementPrefixEnabled, List<String> selectedAliceRoles) {
		GenericMessage updateResponse = new GenericMessage();
		updateResponse.setSuccess("FAILED");
		List<MessageDescription> errors = new ArrayList<>();
		List<MessageDescription> warnings = new ArrayList<>();

		String selectedAliceRolesJson = ((selectedAliceRoles != null && !selectedAliceRoles.isEmpty()) ? selectedAliceRoles.stream()
				.map(role -> "\"" + role + "\"")
				.collect(Collectors.joining(",", "[", "]"))
				: "[]");

		String updateQuery = "update workspace_nsql " +
				"set data = jsonb_set(jsonb_set(jsonb_set(jsonb_set(jsonb_set(jsonb_set(jsonb_set(jsonb_set(jsonb_set(jsonb_set(jsonb_set(jsonb_set(jsonb_set(data,"
				+
				"'{projectDetails," + addQuotes(environment) + ",secureWithIAMRequired}', '" + secureWithIAMRequired
				+ "')," +
				"'{projectDetails," + addQuotes(environment) + ",oneApiVersionShortName}', '"
				+ addQuotes(oneApiVersionShortName) + "')," +
				"'{projectDetails," + addQuotes(environment) + ",isSecuredWithCookie}', '" + isSecuredWithCookie + "'),"
				+
				"'{projectDetails," + addQuotes(environment) + ",deploymentType}', '" + addQuotes(deploymentType)
				+ "')," +
				"'{projectDetails," + addQuotes(environment) + ",clientId}', '" + addQuotes(clientID) + "')," +
				"'{projectDetails," + addQuotes(environment) + ",redirectUri}', '" + addQuotes(redirectUri) + "')," +
				"'{projectDetails," + addQuotes(environment) + ",ignorePaths}', '" + addQuotes(ignorePaths) + "')," +
				"'{projectDetails," + addQuotes(environment) + ",scope}', '" + addQuotes(scope) + "')," +
				"'{projectDetails," + addQuotes(environment) + ",ssoType}', '" + addQuotes(ssoType) + "')," +
				"'{projectDetails," + addQuotes(environment) + ",secureWithDnaRequired}', '" + secureWithDnaRequired
				+ "')," +
				"'{projectDetails," + addQuotes(environment) + ",aliceRoleEnabled}', '" + isAliceRoleEnabled + "')," +
				"'{projectDetails," + addQuotes(environment) + ",entitlementPrefixEnabled}', '" + isEntitlementPrefixEnabled + "')," +
				"'{projectDetails," + addQuotes(environment) + ",selectedAliceRoles}', '" + selectedAliceRolesJson
				+ "')";

		updateQuery += " where lower(data->'projectDetails'->>'projectName') = lower(:projectName)";

		try {
			Query q = em.createNativeQuery(updateQuery);
			q.setParameter("projectName", projectName);
			q.executeUpdate();
			updateResponse.setSuccess("SUCCESS");
			updateResponse.setErrors(new ArrayList<>());
			updateResponse.setWarnings(new ArrayList<>());
			log.info("{} Deployed app config successfully updated for project {} ", environment, projectName);
		} catch (Exception e) {
			MessageDescription errMsg = new MessageDescription("Failed while updating deployed app config");
			errors.add(errMsg);
			log.error("failed to update deployed app config for project {} and environment {} ", projectName,
					environment);
		}
		return updateResponse;
	}

		@Override
	public GenericMessage updateScopedCookiePath(String projectName, String environment, Boolean scopedCookiePath) {
		GenericMessage updateResponse = new GenericMessage();
		updateResponse.setSuccess("FAILED");
		List<MessageDescription> errors = new ArrayList<>();
		String envString = "int".equalsIgnoreCase(environment) ? "intDeploymentDetails" : "prodDeploymentDetails";
		String updateQuery = "update workspace_nsql set data = jsonb_set(data, '{projectDetails," + envString
				+ ",scopedCookiePath}', '" + Boolean.TRUE.equals(scopedCookiePath) + "')"
				+ " where lower(data->'projectDetails'->>'projectName') = lower(:projectName)";
		try {
			Query q = em.createNativeQuery(updateQuery);
			q.setParameter("projectName", projectName);
			q.executeUpdate();
			updateResponse.setSuccess("SUCCESS");
			log.info("scopedCookiePath set to {} for project {} environment {}", scopedCookiePath, projectName,
					environment);
		} catch (Exception e) {
			errors.add(new MessageDescription("Failed while updating scopedCookiePath."));
			log.error("failed to update scopedCookiePath for project {} and environment {}", projectName, environment,
					e);
		}
		updateResponse.setErrors(errors);
		updateResponse.setWarnings(new ArrayList<>());
		return updateResponse;
	}

	@Override
	public GenericMessage updateLatestBuildOrDeployStatus(String status, String environment,Date date,String projectName){

		GenericMessage updateResponse = new GenericMessage();
		updateResponse.setSuccess("FAILED");
		List<MessageDescription> errors = new ArrayList<>();
		List<MessageDescription> warnings = new ArrayList<>();
		String longdate = null;
		if(date!=null)
			longdate = String.valueOf(date.getTime()) ;
			
			String updateQuery = "update workspace_nsql " +
				"set data =   jsonb_set(jsonb_set(jsonb_set(data,"+ 
				"'{projectDetails,lastBuildOrDeployedOn}', '" + longdate + "'),\r\n" +
				"'{projectDetails,lastBuildOrDeployedEnv}', '" + addQuotes(environment) + "'),\r\n" +
				"'{projectDetails,lastBuildOrDeployedStatus}', '" + addQuotes(status) + "')\r\n"  ;

			updateQuery += "where lower(data->'projectDetails'->>'projectName') = lower(:projectName)";

			log.info("updateQuery {}",updateQuery);

		try {
			Query q = em.createNativeQuery(updateQuery);
			q.setParameter("projectName", projectName);
			q.executeUpdate();
			updateResponse.setSuccess("SUCCESS");
			updateResponse.setErrors(new ArrayList<>());
			updateResponse.setWarnings(new ArrayList<>());
			log.info("Latest Build Or Deploy Status successfully for project {} ", projectName);
		}catch(Exception e) {
			MessageDescription errMsg = new MessageDescription("Failed while updating Latest Build Or Deploy Status.");
			errors.add(errMsg);
			log.error("failed to update Latest Build Or Deploy Status for project {} and environment {} ", projectName,environment);
		}
		return updateResponse;

	}

	@Transactional
	@Override
	public GenericMessage updateBuildDetails(String projectName, String environment,CodeServerBuildDetails buildDetails) {
		GenericMessage updateResponse = new GenericMessage();
		updateResponse.setSuccess("FAILED");
		List<MessageDescription> errors = new ArrayList<>();
		List<MessageDescription> warnings = new ArrayList<>();
		Date deployedOn = buildDetails.getLastBuildOn();
		String longdate = null;
		String envString = "intBuildDetails";
		if(deployedOn!=null)
			longdate = String.valueOf(deployedOn.getTime()) ;
			if(!"int".equalsIgnoreCase(environment)){
				envString = "prodBuildDetails";
			}
			UserInfo lastBuildBy = buildDetails.getLastBuildBy();
			String lastBuildByJson = lastBuildBy == null ? "null"
					: "{\"id\": " + addQuotes(lastBuildBy.getId()) + ","
					+ " \"email\": " + addQuotes(lastBuildBy.getEmail()) + ","
					+ " \"lastName\": " + addQuotes(lastBuildBy.getLastName()) + ","
					+ " \"firstName\": " + addQuotes(lastBuildBy.getFirstName()) + ","
					+ " \"department\": " + addQuotes(lastBuildBy.getDepartment()) + ","
					+ " \"gitUserName\": " + addQuotes(lastBuildBy.getGitUserName()) + ","
					+ " \"mobileNumber\": " + addQuotes(lastBuildBy.getMobileNumber()) + "}";
			String updateQuery = "update workspace_nsql " +
				"set data =   jsonb_set(jsonb_set(jsonb_set(jsonb_set(data,'{projectDetails," + envString + "}', " +
				"'{\"version\": " + addQuotes(buildDetails.getVersion()) + "," +
				" \"lastBuildBy\": " + lastBuildByJson + "," +
				" \"lastBuildOn\":" + longdate + "," +
				" \"lastBuildType\": " + addQuotes(buildDetails.getLastBuildType()) + "," +
				" \"lastBuildBranch\": " + addQuotes(buildDetails.getLastBuildBranch()) + "," +
				" \"gitjobRunID\": " + addQuotes(buildDetails.getGitjobRunID()) + "," +
				" \"lastBuildFailureReason\": " + addQuotes(buildDetails.getLastBuildFailureReason()) + "," +
				" \"lastBuildStatus\": " + addQuotes(buildDetails.getLastBuildStatus()) +"}'),\r\n" + 
				"'{projectDetails,lastBuildOrDeployedOn}', '" + longdate + "'),\r\n" +
				"'{projectDetails,lastBuildOrDeployedEnv}', '" + addQuotes(environment) + "'),\r\n" +
				"'{projectDetails,lastBuildOrDeployedStatus}', '" + addQuotes(buildDetails.getLastBuildStatus()) + "')\r\n"  ;

			updateQuery += "where lower(data->'projectDetails'->>'projectName') = lower(:projectName)";

			log.info("updateQuery {}",updateQuery);

		try {
			Query q = em.createNativeQuery(updateQuery);
			q.setParameter("projectName", projectName);
			q.executeUpdate();
			updateResponse.setSuccess("SUCCESS");
			updateResponse.setErrors(new ArrayList<>());
			updateResponse.setWarnings(new ArrayList<>());
			log.info("build details updated successfully for project {} ", projectName);
		}catch(Exception e) {
			MessageDescription errMsg = new MessageDescription("Failed while updating build details.");
			errors.add(errMsg);
			log.error("failed to update build details for project {} and environment {} , branch {} ", projectName,
					environment, buildDetails.getLastBuildBranch(), e);
		}
		return updateResponse;
	}
	
	private String addQuotes(String value) {
		if(value!=null && !"null".equalsIgnoreCase(value)){
			String escaped = value
            		.replace("\\", "\\\\")
            		.replace("\"", "\\\"")  
            		.replace("'", "''"); 
			return "\"" + escaped + "\"";
		}
		else
			return null;
	}

	@Override
	public void updateDeletedStatusForProject(String projectName) {
		String updateQuery = "UPDATE workspace_nsql SET data = jsonb_set(data, '{status}', '\"DELETED\"') "
				+ " where lower(jsonb_extract_path_text(data,'projectDetails','projectName')) "
				+ "= lower(:projectName) and lower(jsonb_extract_path_text(data,'status')) <> 'deleted'";
		try {
			Query q = em.createNativeQuery(updateQuery);
			q.setParameter("projectName", projectName);
			q.executeUpdate();
			log.info("updated all workspaces under project {} to DELETED state", projectName);
		}catch(Exception e) {
			log.error("Failed to update workspaces under project {} to DELETED state with exception {}", projectName, e.getMessage());
		}
	}

	@Override
	public Integer getTotalCountOfWorkSpace() {
		String query = "select count(*) from workspace_nsql where jsonb_extract_path_text(data,'status')  in ('CREATED')";
		Query q = em.createNativeQuery(query);
		BigInteger results = (BigInteger) q.getSingleResult();
		return results.intValue();
	}

	@Override
	public List<String> getAllWorkspaceIds() {
		List<String> records = new ArrayList<>();

		String getQuery = "select jsonb_extract_path_text(data,'workspaceId') as wsid from workspace_nsql where "
				+ "lower(jsonb_extract_path_text(data,'status')) not in ('create_requested','deleted','collaboration_requested') ;" ;				
		try {
			Query q = em.createNativeQuery(getQuery);
			records = q.getResultList();
			if (records != null && !records.isEmpty()) {
				log.info("Found {} workspaces in project {} which are not in deleted state", records.size());
			}
		} catch (Exception e) {
			log.error("Failed to query workspaces under project {} , which are not in deleted state");
		}
		return records;
	}


	@Override
	public CodeServerWorkspaceValidateVO validateCodespace(String id, String userId) {
		String getQuery = "SELECT COUNT(*) > 0 AS hasPermission " +
				"FROM workspace_nsql " +
				"WHERE jsonb_extract_path_text(data, 'workspaceId') = (:id) " +
				"AND LOWER(jsonb_extract_path_text(data, 'gitUserName')) = LOWER(:userId) " +
				"AND LOWER(jsonb_extract_path_text(data, 'status')) NOT IN ('create_requested', 'deleted', 'collaboration_requested', 'create_failed')";

		try {
			Query q = em.createNativeQuery(getQuery);
			q.setParameter("id", id);
			q.setParameter("userId", userId);

			List<Boolean> resultList = q.getResultList();
			if (!resultList.isEmpty() && resultList.get(0)) {
				CodeServerWorkspaceValidateVO validateVO = new CodeServerWorkspaceValidateVO();
				validateVO.setIsValid(true);
				return validateVO;
			}
		} catch (Exception e) {
			log.error("Failed to query workspaces under project {} , which are not in deleted state");
		}
		// If no record matched or an exception occurred, return CodeServerWorkspaceValidateVO with isValid set to false
		CodeServerWorkspaceValidateVO validateVO = new CodeServerWorkspaceValidateVO();
		validateVO.setIsValid(false);
		return validateVO;
	}

	@Override
	public boolean isProjectOwnerOrAdmin(String userId) {
		String query = """
				SELECT EXISTS (SELECT 1 FROM workspace_nsql
				 WHERE lower(COALESCE(jsonb_extract_path_text(data, 'status'), '')) NOT IN ('deleted', 'create_failed')
				 AND (lower(jsonb_extract_path_text(data, 'projectDetails', 'projectOwner', 'id')) = lower(:userId)
				   OR EXISTS (SELECT 1 FROM jsonb_array_elements(
				        CASE WHEN jsonb_typeof(data -> 'projectDetails' -> 'projectCollaborators') = 'array'
				             THEN data -> 'projectDetails' -> 'projectCollaborators' ELSE cast('[]' AS jsonb) END) AS collab
				      WHERE lower(collab ->> 'id') = lower(:userId)
				        AND lower(COALESCE(collab ->> 'isAdmin', 'false')) = 'true')))
				""";
		try {
			Query queryResult = em.createNativeQuery(query);
			queryResult.setParameter("userId", userId);
			return Boolean.TRUE.equals(queryResult.getSingleResult());
		} catch (Exception e) {
			log.warn("Failed to check Codespaces project owner or admin eligibility");
			return false;
		}
	}

	@Override
	public CodeServerWorkspaceNsql findByWorkspaceId(String wsId) {

		CriteriaBuilder cb = em.getCriteriaBuilder();
		CriteriaQuery<CodeServerWorkspaceNsql> cq = cb.createQuery(CodeServerWorkspaceNsql.class);
		Root<CodeServerWorkspaceNsql> root = cq.from(entityClass);
		CriteriaQuery<CodeServerWorkspaceNsql> byName = cq.select(root);
		Predicate con1 = cb.equal(cb.lower(
				cb.function("jsonb_extract_path_text", String.class, root.get("data"), cb.literal("workspaceId"))),
				wsId.toLowerCase());
		Predicate con2 = cb.notEqual(cb.lower(
				cb.function("jsonb_extract_path_text", String.class, root.get("data"), cb.literal("status"))),
				"DELETED".toLowerCase());
		Predicate pMain = cb.and(con1, con2);
		cq.where(con1);
		TypedQuery<CodeServerWorkspaceNsql> byNameQuery = em.createQuery(byName);
		List<CodeServerWorkspaceNsql> entities = byNameQuery.getResultList();
		if (entities != null && entities.size() > 0)
			return entities.get(0);
		else
			return null;
	
	}

	@Override
	public List<CodespaceSecurityConfigDto> getAllSecurityConfigs(Integer offset, Integer limit,String projectName){
		List<CodespaceSecurityConfigDto> data = new ArrayList<>();

		List<Object[]> results = new ArrayList<>();
		String getQuery;
				  if(projectName == null||"".equalsIgnoreCase(projectName)){
					getQuery = "SELECT DISTINCT ON (jsonb_extract_path_text(data, 'projectDetails', 'projectName'))"+
					"cast(jsonb_extract_path_text(data,'projectDetails','projectName') as text) as PROJECT_NAME, cast(id as text) as COLUMN_ID,  " +
                  "cast(jsonb_extract_path_text(data,'projectDetails','projectOwner') as text) as PROJECT_OWNER, " +
                  "cast(jsonb_extract_path_text(data,'projectDetails','securityConfig') as text) as SECURITY_CONFIG " +
                  "FROM workspace_nsql WHERE lower(jsonb_extract_path_text(data,'projectDetails','securityConfig','status')) in('requested','accepted') AND lower(jsonb_extract_path_text(data,'status')) in('created') ";
				  }
				  else{
					getQuery = "SELECT DISTINCT ON (jsonb_extract_path_text(data, 'projectDetails', 'projectName'))"+
					"cast(jsonb_extract_path_text(data,'projectDetails','projectName') as text) as PROJECT_NAME, cast(id as text) as COLUMN_ID,  " +
                  "cast(jsonb_extract_path_text(data,'projectDetails','projectOwner') as text) as PROJECT_OWNER, " +
                  "cast(jsonb_extract_path_text(data,'projectDetails','securityConfig') as text) as SECURITY_CONFIG " +
                  "FROM workspace_nsql WHERE lower(jsonb_extract_path_text(data,'projectDetails','projectName'))=lower(:projectName) AND lower(jsonb_extract_path_text(data,'status')) in('created') ";
				  }
		if (limit > 0)
			  getQuery = getQuery + " limit " + limit;
	  	if (offset >= 0)
			  getQuery = getQuery + " offset " + offset;
		try {
			Query q = em.createNativeQuery(getQuery);
			if (projectName != null && !projectName.isEmpty()) {
				q.setParameter("projectName", projectName);
			}
			results = q.getResultList();

			ObjectMapper mapper = new ObjectMapper();
			for(Object[] rowData : results){
				CodespaceSecurityConfigDto rowDetails = new CodespaceSecurityConfigDto();
				if(rowData !=null){
					rowDetails.setId((String)rowData[1]);
					try{
						rowDetails.setProjectName((String)rowData[0]);
						
						UserInfo userDetails = mapper.readValue(rowData[2].toString(), UserInfo.class);
						rowDetails.setProjectOwner(userDetails);

						CodespaceSecurityConfig recordDetails = mapper.readValue(rowData[3].toString(), CodespaceSecurityConfig.class);
						rowDetails.setSecurityConfig(recordDetails);
					}catch(Exception e){
						log.error("exception occure while mapping data :{} ",e.getMessage());
						rowDetails.setSecurityConfig(null);
					}
					data.add(rowDetails);
				}
			}

			if(data!=null && !data.isEmpty()) {
																
				log.info("Found {} workspaces which are in requested and accepted state", data.size());
			}
		}catch(Exception e) {
			log.error("Failed to query workspaces under project , which are in requested and accepted state");
		}
		return data;
	}

	@Override
	public GenericMessage updateSecurityConfigStatus(String projectName, String status) {
		GenericMessage updateResponse = new GenericMessage();
		updateResponse.setSuccess("FAILED");
		List<MessageDescription> errors = new ArrayList<>();
		List<MessageDescription> warnings = new ArrayList<>();

		String updateQuery = "update workspace_nsql\r\n"
				+ "set data = jsonb_set(data, '{projectDetails,securityConfig}', \r\n"
				+ " '{\"status\": " + addQuotes(status)
				+ "}' )\n" + "\\:" + "\\:" + "jsonb \n"
				+ "where lower(data->'projectDetails'->>'projectName') = lower(:projectName)" + " and lower(jsonb_extract_path_text(data,'status')) <> 'deleted'";
		try {
			Query q = em.createNativeQuery(updateQuery);
			q.setParameter("projectName", projectName);
			q.executeUpdate();
			updateResponse.setSuccess("SUCCESS");
			updateResponse.setErrors(new ArrayList<>());
			updateResponse.setWarnings(new ArrayList<>());
			log.info("security config status updated successfully for project {} ", projectName);
		} catch (Exception e) {
			MessageDescription errMsg = new MessageDescription("Failed while updating the security config status.");
			errors.add(errMsg);
			log.error("Failed while updating the security config status with Exception {} ", e.getMessage());
		}
		return updateResponse;
	}


	@Override
	public List<String> getWorkspaceIdsByProjectName( String projectName) {
		List<String> workspaceIds = new ArrayList<>();

		String getQuery = "select jsonb_extract_path_text(data,'workspaceId') as workspaceId "
				+ "from workspace_nsql "
				+ "where lower(jsonb_extract_path_text(data,'projectDetails','projectName'))"
				+ "= lower(:projectName) and lower(jsonb_extract_path_text(data,'status')) <> 'deleted'";
		
		try {
			Query q = em.createNativeQuery(getQuery);
			q.setParameter("projectName", projectName);
			workspaceIds = q.getResultList();
			if (workspaceIds != null && !workspaceIds.isEmpty()) {
				log.info("Found {} workspaces with project name {} which are not in deleted state", workspaceIds.size(), projectName);
			}
		} catch (Exception e) {
			log.error("Failed to query workspaces under project name {} , which are not in deleted state", projectName);
		}
		return workspaceIds;
		
	}

	@Override
	public CodeServerWorkspaceNsql findDataById(String id) {

		// String getQuery = "select data "
		// 	+ "from workspace_nsql "
		// 	+ "where id "
		// 	+ "in('"+ id +"') and lower(jsonb_extract_path_text(data,'status')) <> 'deleted'";
		// try {
		// 	Query q = em.createNativeQuery(getQuery);
		// 	List<CodeServerWorkspaceNsql> entities = q.getResultList();
		// if (entities != null && entities.size() > 0){
		// 	log.info("Found data for given id {} which are not in deleted state", id);
		// 	return entities.get(0);
			
		// }else{
		// 	return null;
		// }
		// }catch(Exception e){
		// 	log.info("Caught Exception while getting  data for given id {} which are not in deleted state", id);
		// }
		// return null;
		// String getAllStmt = "select cast(data as text) "
		// 			+ "from workspace_nsql "
		// 			+ "where id "
		// 			+ "in('" + id + "') and lower(jsonb_extract_path_text(data,'status')) <> 'deleted'";
																		
		// Query q = em.createNativeQuery(getAllStmt);
		// ObjectMapper mapper = new ObjectMapper();
		// List<Object[]> results = q.getResultList();
		// List<CodeServerWorkspaceNsql> convertedResults = results.stream().map(temp -> {
		// 	CodeServerWorkspaceNsql entity = new CodeServerWorkspaceNsql();
		// 	try {
		// 		String jsonData = temp[0] != null ? temp[0].toString() : "";
		// 		CodeServerWorkspace codespaceJson = mapper.readValue(jsonData, CodeServerWorkspace.class);
		// 		entity.setData(codespaceJson);
		// 	} catch (Exception e) {
		// 		log.error("Failed while fetching the codespace project details using native query with exception {} ", e.getMessage());
		// 	}			
		// 	return entity;
		// }).collect(Collectors.toList());
		// return convertedResults.get(0);

		CriteriaBuilder cb = em.getCriteriaBuilder();
		CriteriaQuery<CodeServerWorkspaceNsql> cq = cb.createQuery(CodeServerWorkspaceNsql.class);
		Root<CodeServerWorkspaceNsql> root = cq.from(entityClass);
		CriteriaQuery<CodeServerWorkspaceNsql> byName = cq.select(root);
		Predicate con1 = cb.equal(root.get("id"),id);		
		Predicate con2 = cb.notEqual(cb.lower(
				cb.function("jsonb_extract_path_text", String.class, root.get("data"), cb.literal("status"))),
				"DELETED".toLowerCase());
		Predicate pMain = cb.and(con1, con2);
		cq.where(pMain);
		cq.orderBy(cb.desc(cb.function("jsonb_extract_path_text", Date.class, root.get("data"), cb.literal("intiatedOn"))));
		TypedQuery<CodeServerWorkspaceNsql> byNameQuery = em.createQuery(byName);
		List<CodeServerWorkspaceNsql> entities = byNameQuery.getResultList();
		if (entities != null && entities.size() > 0)
			return entities.get(0);
		else
			return null;



	}

	@Override
	public GenericMessage updateGovernanceDetails(String projectName, CodeServerLeanGovernanceFeilds newGovFeilds) {
		GenericMessage updateResponse = new GenericMessage();
		updateResponse.setSuccess("FAILED");
		List<MessageDescription> errors = new ArrayList<>();
		List<MessageDescription> warnings = new ArrayList<>();
		// String ArrayTagstoJsonb = "[" + String.join(",", newGovFeilds.getTags()) +
		// "]";
		List<String> tags = newGovFeilds.getTags();
		String ArrayTagstoJsonb = "[" + tags.stream().map(tag -> "\"" + tag + "\"").collect(Collectors.joining(","))
				+ "]";

		String updateQuery = "update workspace_nsql\n"
				+ "set data = jsonb_set(data, '{projectDetails,dataGovernance}',\n"
				+ " '{\"tags\": " + ArrayTagstoJsonb + ","
				+ " \"piiData\": " + newGovFeilds.getPiiData() + ","
				+ " \"enableDeployApproval\": " + newGovFeilds.getEnableDeployApproval() + ","
				+ " \"archerId\": " + addQuotes(newGovFeilds.getArcherId()) + ","
				+ " \"division\": " + addQuotes(newGovFeilds.getDivision()) + ","
				+ " \"department\": " + addQuotes(newGovFeilds.getDepartment()) + ","
				+ " \"divisionId\": " + addQuotes(newGovFeilds.getDivisionId()) + ","
				+ " \"division\": " + addQuotes(newGovFeilds.getDivision()) + ","
				+ " \"description\": " + addQuotes(newGovFeilds.getDescription()) + ","
				+ " \"procedureID\": " + addQuotes(newGovFeilds.getProcedureID()) + ","
				+ " \"subDivisionId\": " + addQuotes(newGovFeilds.getSubDivisionId()) + ","
				+ " \"subDivision\": " + addQuotes(newGovFeilds.getSubDivision()) + ","
				+ " \"typeOfProject\": " + addQuotes(newGovFeilds.getTypeOfProject()) + ","
				+ " \"classificationType\": " + addQuotes(newGovFeilds.getClassificationType()) + "}')\n"
				+ "where lower(data->'projectDetails'->>'projectName') = lower(:projectName)";

		try {
			Query q = em.createNativeQuery(updateQuery);
			q.setParameter("projectName", projectName);
			q.executeUpdate();
			updateResponse.setSuccess("SUCCESS");
			updateResponse.setErrors(new ArrayList<>());
			updateResponse.setWarnings(new ArrayList<>());
			log.info("Governance details updated successfully for project {} ", projectName);
		} catch (Exception e) {
			MessageDescription errMsg = new MessageDescription("Failed while updating the governance details.");
			errors.add(errMsg);
			log.error("Governance details Failed while updating the governance with Exception {} ", e.getMessage());
		}
		return updateResponse;

	}

	@Override
	public List<CodeServerWorkspaceNsql> findAllByUniqueLiteral()
	{
		String query = "SELECT DISTINCT ON (jsonb_extract_path_text(data, 'projectDetails', 'projectName')) *"
		+" FROM workspace_nsql"
		+" WHERE jsonb_extract_path_text(data, 'status') != 'DELETED'";
		Query q = em.createNativeQuery(query, CodeServerWorkspaceNsql.class);
		List<CodeServerWorkspaceNsql> result = q.getResultList();
        return result != null ? result : new ArrayList<>();
	}

	@Override
	public GitRunIdDetailsDto getGitRunId(String projectName) {

		String query = """
				SELECT
					jsonb_extract_path_text(data,'projectDetails','lastBuildOrDeployedStatus') AS status,
					jsonb_extract_path_text(data,'projectDetails','lastBuildOrDeployedEnv') AS env,
					jsonb_extract_path_text(data,'projectDetails','projectName') AS projectName,
					jsonb_extract_path_text(data,'projectDetails','projectOwner','gitUserName') AS gitUserName,

					CASE
						WHEN jsonb_extract_path_text(data,'projectDetails','lastBuildOrDeployedStatus')
							IN ('BUILD_REQUESTED','BUILD_SUCCESS','BUILD_FAILED')
						AND jsonb_extract_path_text(data,'projectDetails','lastBuildOrDeployedEnv') = 'int'
							THEN jsonb_extract_path_text(data,'projectDetails','intBuildDetails','gitjobRunID')

						WHEN jsonb_extract_path_text(data,'projectDetails','lastBuildOrDeployedStatus')
							IN ('BUILD_REQUESTED','BUILD_SUCCESS','BUILD_FAILED')
						AND jsonb_extract_path_text(data,'projectDetails','lastBuildOrDeployedEnv') = 'prod'
							THEN jsonb_extract_path_text(data,'projectDetails','prodBuildDetails','gitjobRunID')

						WHEN jsonb_extract_path_text(data,'projectDetails','lastBuildOrDeployedStatus')
						IN ('DEPLOY_REQUESTED','DEPLOYED','DEPLOYMENT_FAILED')
					AND jsonb_extract_path_text(data,'projectDetails','lastBuildOrDeployedEnv') = 'int'
						THEN jsonb_extract_path_text(data,'projectDetails','intDeploymentDetails','gitjobRunID')

					WHEN jsonb_extract_path_text(data,'projectDetails','lastBuildOrDeployedStatus')
						IN ('DEPLOY_REQUESTED','DEPLOYED','DEPLOYMENT_FAILED')
				AND jsonb_extract_path_text(data,'projectDetails','lastBuildOrDeployedEnv') = 'prod'
						THEN jsonb_extract_path_text(data,'projectDetails','prodDeploymentDetails','gitjobRunID')

						ELSE NULL
					END AS gitJobRunId

				FROM public.workspace_nsql
				WHERE lower(jsonb_extract_path_text(data,'projectDetails','projectName')) = lower(CAST(? AS text))
			""";

		try
		{
			Query q = em.createNativeQuery(query);
			q.setParameter(1, projectName);
			ObjectMapper mapper = new ObjectMapper();
			List<Object[]> results = q.getResultList();
			if (results.isEmpty()) {
				return null;
			}

			Object[] row = results.get(0);

			GitRunIdDetailsDto dto = new GitRunIdDetailsDto();
			dto.setStatus((String) row[0]);
			dto.setEnvironment((String) row[1]);
			dto.setProjectName((String) row[2]);
			dto.setOwner((String) row[3]);
			dto.setGitjobRunId((String) row[4]);

			return dto;
		}
		catch (Exception e)
		{
			e.printStackTrace();
			log.error("Failed while fetching the Git Run Id Details using native query with exception {} ", e.getMessage());
			return null;
		}
	}

	@Transactional
	@Override
	public boolean updateGitRunIdStatus(String projectName, String status, String environment) {

		String updateQuery;

		if ("int".equalsIgnoreCase(environment) &&
			("BUILD_REQUESTED".equalsIgnoreCase(status)
				|| "BUILD_SUCCESS".equalsIgnoreCase(status)
				|| "BUILD_FAILED".equalsIgnoreCase(status))) {

			updateQuery =
				"update workspace_nsql set data = jsonb_set(" +
				"jsonb_set(data, '{projectDetails,lastBuildOrDeployedStatus}', '" + addQuotes(status) + "', true)," +
				"'{projectDetails,intBuildDetails,lastBuildStatus}', '" + addQuotes(status) + "', true)";

		} else if ("prod".equalsIgnoreCase(environment) &&
			("BUILD_REQUESTED".equalsIgnoreCase(status)
				|| "BUILD_SUCCESS".equalsIgnoreCase(status)
				|| "BUILD_FAILED".equalsIgnoreCase(status))) {

			updateQuery =
				"update workspace_nsql set data = jsonb_set(" +
				"jsonb_set(data, '{projectDetails,lastBuildOrDeployedStatus}', '" + addQuotes(status) + "', true)," +
				"'{projectDetails,prodBuildDetails,lastBuildStatus}', '" + addQuotes(status) + "', true)";

		} else if ("int".equalsIgnoreCase(environment) &&
			("DEPLOY_REQUESTED".equalsIgnoreCase(status)
				|| "DEPLOYED".equalsIgnoreCase(status)
				|| "DEPLOYMENT_FAILED".equalsIgnoreCase(status))) {

			updateQuery =
				"update workspace_nsql set data = jsonb_set(" +
				"jsonb_set(data, '{projectDetails,lastBuildOrDeployedStatus}', '" + addQuotes(status) + "', true)," +
				"'{projectDetails,intDeploymentDetails,lastDeploymentStatus}', '" + addQuotes(status) + "', true)";

		} else if ("prod".equalsIgnoreCase(environment) &&
			("DEPLOY_REQUESTED".equalsIgnoreCase(status)
				|| "DEPLOYED".equalsIgnoreCase(status)
				|| "DEPLOYMENT_FAILED".equalsIgnoreCase(status))) {

			updateQuery =
				"update workspace_nsql set data = jsonb_set(" +
				"jsonb_set(data, '{projectDetails,lastBuildOrDeployedStatus}', '" + addQuotes(status) + "', true)," +
				"'{projectDetails,prodDeploymentDetails,lastDeploymentStatus}', '" + addQuotes(status) + "', true)";

		} else {
			log.warn(
				"Fallback global status update used. project={} env={} status={}",
				projectName, environment, status
			);

			updateQuery =
				"update workspace_nsql set data = jsonb_set(" +
				"data, '{projectDetails,lastBuildOrDeployedStatus}', '" + addQuotes(status) + "', true)";
		}

		updateQuery +=
			" where lower(data->'projectDetails'->>'projectName') = lower(:projectName)";

		try {
			log.info("Final update query = {}", updateQuery);

			Query q = em.createNativeQuery(updateQuery);
			q.setParameter("projectName", projectName);
			int rows = q.executeUpdate();

			if (rows == 0) {
				log.warn("No rows updated for project {}", projectName);
				return false;
			}

			log.info("Git Run Id Status updated successfully for project {}", projectName);
			return true;

		} catch (Exception e) {
			log.error("Failed while updating the Git Run Id Status", e);
			return false;
		}
	}

	@Transactional
	@Override
	public boolean updateBuildDeployAuditStatus(String projectName,String status,String environment,String gitJobRunId) {

		if (gitJobRunId == null) {
			log.warn("gitJobRunId is null, skipping audit update");
			return false;
		}

		String updateQuery;

		if ("int".equalsIgnoreCase(environment) &&
			("BUILD_REQUESTED".equalsIgnoreCase(status)
				|| "BUILD_SUCCESS".equalsIgnoreCase(status)
				|| "BUILD_FAILED".equalsIgnoreCase(status))) {

			updateQuery =
				"update build_deploy_nsql set data = jsonb_set(data," +
				"'{intBuildAuditLogs}', (" +
				" select jsonb_agg(" +
				"   case when log->>'gitjobRunID' = '" + gitJobRunId + "' then " +
				"     jsonb_set(log, '{buildStatus}', to_jsonb(CAST('" + status + "' AS text)), true) " +
				"   else log end" +
				" ) from jsonb_array_elements(data->'intBuildAuditLogs') as log" +
				" ), true)";

		} else if ("prod".equalsIgnoreCase(environment) &&
			("BUILD_REQUESTED".equalsIgnoreCase(status)
				|| "BUILD_SUCCESS".equalsIgnoreCase(status)
				|| "BUILD_FAILED".equalsIgnoreCase(status))) {

			updateQuery =
				"update build_deploy_nsql set data = jsonb_set(data," +
				"'{prodBuildAuditLogs}', (" +
				" select jsonb_agg(" +
				"   case when log->>'gitjobRunID' = '" + gitJobRunId + "' then " +
				"     jsonb_set(log, '{buildStatus}', to_jsonb(CAST('" + status + "' AS text)), true) " +
				"   else log end" +
				" ) from jsonb_array_elements(data->'prodBuildAuditLogs') as log" +
				" ), true)";

		} else if ("int".equalsIgnoreCase(environment) &&
			("DEPLOY_REQUESTED".equalsIgnoreCase(status)
				|| "DEPLOYED".equalsIgnoreCase(status)
				|| "DEPLOYMENT_FAILED".equalsIgnoreCase(status))) {

			updateQuery =
				"update build_deploy_nsql set data = jsonb_set(data," +
				"'{intDeploymentAuditLogs}', (" +
				" select jsonb_agg(" +
				"   case when log->>'gitjobRunID' = '" + gitJobRunId + "' then " +
				"     jsonb_set(log, '{deploymentStatus}', to_jsonb(CAST('" + status + "' AS text)), true) " +
				"   else log end" +
				" ) from jsonb_array_elements(data->'intDeploymentAuditLogs') as log" +
				" ), true)";

		} else if ("prod".equalsIgnoreCase(environment) &&
			("DEPLOY_REQUESTED".equalsIgnoreCase(status)
				|| "DEPLOYED".equalsIgnoreCase(status)
				|| "DEPLOYMENT_FAILED".equalsIgnoreCase(status))) {

			updateQuery =
				"update build_deploy_nsql set data = jsonb_set(data," +
				"'{prodDeploymentAuditLogs}', (" +
				" select jsonb_agg(" +
				"   case when log->>'gitjobRunID' = '" + gitJobRunId + "' then " +
				"     jsonb_set(log, '{deploymentStatus}', to_jsonb(CAST('" + status + "' AS text)), true) " +
				"   else log end" +
				" ) from jsonb_array_elements(data->'prodDeploymentAuditLogs') as log" +
				" ), true)";

		} else {
			log.warn("No matching audit update rule for env={} status={}", environment, status);
			return false;
		}

		updateQuery +=
			" where lower(data->>'projectName') = lower(:projectName)";

		try {
			log.info("Final audit update query = {}", updateQuery);

			Query q = em.createNativeQuery(updateQuery);
			q.setParameter("projectName", projectName);
			int rows = q.executeUpdate();

			if (rows == 0) {
				log.warn("No audit rows updated for project {}", projectName);
				return false;
			}

			log.info("Build Deploy Audit Status updated successfully for project {}", projectName);
			return true;

		} catch (Exception e) {
			log.error("Failed while updating the Build Deploy Audit Status", e);
			return false;
		}
	}

	@Override
	public boolean isResourceCapExempt(String projectName, String environment) {
		if (projectName == null || projectName.isEmpty()) {
			return false;
		}
		String flagName = "prod".equalsIgnoreCase(environment) ? "resourceCapExemptProd" : "resourceCapExemptInt";
		CriteriaBuilder cb = em.getCriteriaBuilder();
		CriteriaQuery<Long> cq = cb.createQuery(Long.class);
		Root<CodeServerWorkspaceNsql> root = cq.from(entityClass);
		CriteriaQuery<Long> exemptCount = cq.select(cb.count(root));
		Predicate con1 = cb.equal(cb.lower(
				cb.function("jsonb_extract_path_text", String.class, root.get("data"), cb.literal("projectDetails"), cb.literal("projectName"))),
				projectName.toLowerCase());
		Predicate con2 = cb.notEqual(cb.lower(
				cb.function("jsonb_extract_path_text", String.class, root.get("data"), cb.literal("status"))),
				"DELETED".toLowerCase());
		Predicate con3 = cb.equal(cb.lower(
				cb.function("jsonb_extract_path_text", String.class, root.get("data"), cb.literal("projectDetails"), cb.literal(flagName))),
				"true");
		cq.where(cb.and(con1, con2, con3));
		Long count = em.createQuery(exemptCount).getSingleResult();
		boolean exempt = count != null && count > 0;
		log.info("[Resources] Resource cap exemption for project {} in env {} ({}): {}", projectName, environment, flagName, exempt);
		return exempt;
	}

	@Override
	public List<CodespaceResourceExemptionDto> getAllResourceCapExemptions(Integer offset, Integer limit,
			String projectName) {
		List<CodespaceResourceExemptionDto> data = new ArrayList<>();
		boolean filterByProject = projectName != null && !projectName.trim().isEmpty();
		StringBuilder getQuery = new StringBuilder(
				"select project_name, project_owner, owner_workspace_id, workspace_count, exempt_int, exempt_prod from ( "
						+ "select jsonb_extract_path_text(data,'projectDetails','projectName') as project_name, "
						+ "max(jsonb_extract_path_text(data,'projectDetails','projectOwner')) as project_owner, "
						+ "coalesce(max(case when lower(jsonb_extract_path_text(data,'workspaceOwner','id')) = lower(jsonb_extract_path_text(data,'projectDetails','projectOwner','id')) then id end), max(id)) as owner_workspace_id, "
						+ "count(*) as workspace_count, "
						+ "bool_or(lower(coalesce(jsonb_extract_path_text(data,'projectDetails','resourceCapExemptInt'),'false')) = 'true') as exempt_int, "
						+ "bool_or(lower(coalesce(jsonb_extract_path_text(data,'projectDetails','resourceCapExemptProd'),'false')) = 'true') as exempt_prod "
						+ "from workspace_nsql "
						+ "where lower(jsonb_extract_path_text(data,'status')) <> 'deleted' ");
		if (filterByProject) {
			getQuery.append("and lower(jsonb_extract_path_text(data,'projectDetails','projectName')) like :projectName ");
		}
		getQuery.append("group by project_name ) projects order by (exempt_int or exempt_prod) desc, project_name");

		try {
			Query q = em.createNativeQuery(getQuery.toString());
			if (filterByProject) {
				q.setParameter("projectName", "%" + projectName.trim().toLowerCase() + "%");
			}
			if (offset != null && offset >= 0) {
				q.setFirstResult(offset);
			}
			if (limit != null && limit > 0) {
				q.setMaxResults(limit);
			}

			List<Object[]> results = q.getResultList();
			ObjectMapper mapper = new ObjectMapper();
			for (Object[] rowData : results) {
				if (rowData == null) {
					continue;
				}
				CodespaceResourceExemptionDto rowDetails = new CodespaceResourceExemptionDto();
				rowDetails.setProjectName((String) rowData[0]);
				if (rowData[1] != null) {
					try {
						rowDetails.setProjectOwner(mapper.readValue(rowData[1].toString(), UserInfo.class));
					} catch (Exception e) {
						log.error("Failed to map project owner of project {}", rowData[0]);
					}
				}
				rowDetails.setOwnerWorkspaceId((String) rowData[2]);
				rowDetails.setWorkspaceCount(rowData[3] != null ? ((Number) rowData[3]).intValue() : 0);
				rowDetails.setExemptInt(Boolean.TRUE.equals(rowData[4]));
				rowDetails.setExemptProd(Boolean.TRUE.equals(rowData[5]));
				data.add(rowDetails);
			}
			log.info("Found {} codespace projects for the resource cap exemption listing", data.size());
		} catch (Exception e) {
			log.error("Failed to query the resource cap exemption listing with exception {}", e.getMessage());
		}
		return data;
	}

	@Override
	public Integer getResourceCapExemptionsCount(String projectName) {
		boolean filterByProject = projectName != null && !projectName.trim().isEmpty();
		StringBuilder countQuery = new StringBuilder(
				"select count(distinct jsonb_extract_path_text(data,'projectDetails','projectName')) "
						+ "from workspace_nsql "
						+ "where lower(jsonb_extract_path_text(data,'status')) <> 'deleted' ");
		if (filterByProject) {
			countQuery.append("and lower(jsonb_extract_path_text(data,'projectDetails','projectName')) like :projectName");
		}
		try {
			Query q = em.createNativeQuery(countQuery.toString());
			if (filterByProject) {
				q.setParameter("projectName", "%" + projectName.trim().toLowerCase() + "%");
			}
			Object count = q.getSingleResult();
			return count != null ? ((Number) count).intValue() : 0;
		} catch (Exception e) {
			log.error("Failed to count codespace projects with exception {}", e.getMessage());
			return 0;
		}
	}

	@Override
	@Transactional
	public GenericMessage updateResourceCapExemption(String projectName, String environment, boolean exempt) {
		GenericMessage updateResponse = new GenericMessage();
		updateResponse.setSuccess("FAILED");
		updateResponse.setWarnings(new ArrayList<>());
		List<MessageDescription> errors = new ArrayList<>();
		updateResponse.setErrors(errors);

		if (projectName == null || projectName.trim().isEmpty()) {
			errors.add(new MessageDescription("Project name is mandatory."));
			return updateResponse;
		}
		String flagName = "prod".equalsIgnoreCase(environment) ? "resourceCapExemptProd" : "resourceCapExemptInt";
		String updateQuery = "update workspace_nsql set data = jsonb_set(data, '{projectDetails," + flagName + "}', "
				+ "to_jsonb(" + (exempt ? "true" : "false") + "), true) "
				+ "where lower(jsonb_extract_path_text(data,'projectDetails','projectName')) = :projectName "
				+ "and lower(jsonb_extract_path_text(data,'status')) <> 'deleted'";
		try {
			Query q = em.createNativeQuery(updateQuery);
			q.setParameter("projectName", projectName.trim().toLowerCase());
			int updatedRows = q.executeUpdate();
			if (updatedRows < 1) {
				errors.add(new MessageDescription("No workspaces found for project " + projectName + "."));
				log.warn("No workspaces updated while setting {} to {} for project {}", flagName, exempt, projectName);
				return updateResponse;
			}
			updateResponse.setSuccess("SUCCESS");
			log.info("Set {} to {} on {} workspaces of project {}", flagName, exempt, updatedRows, projectName);
		} catch (Exception e) {
			errors.add(new MessageDescription("Failed while updating the resource cap exemption."));
			log.error("Failed while updating {} for project {} with exception", flagName, projectName, e);
		}
		return updateResponse;
	}

	@Override
	public List<CodeServerWorkspaceNsql> findAllbyProjectName(String projectName) {
		CriteriaBuilder cb = em.getCriteriaBuilder();
		CriteriaQuery<CodeServerWorkspaceNsql> cq = cb.createQuery(CodeServerWorkspaceNsql.class);
		Root<CodeServerWorkspaceNsql> root = cq.from(entityClass);
		CriteriaQuery<CodeServerWorkspaceNsql> byName = cq.select(root);
		Predicate con1 = cb.equal(cb.lower(
				cb.function("jsonb_extract_path_text", String.class, root.get("data"), cb.literal("projectDetails"), cb.literal("projectName"))),
				projectName.toLowerCase());
		Predicate con3 = cb.notEqual(cb.lower(
				cb.function("jsonb_extract_path_text", String.class, root.get("data"), cb.literal("status"))),
				"DELETED".toLowerCase());
		Predicate pMain = cb.and(con1, con3);
		cq.where(pMain);
		TypedQuery<CodeServerWorkspaceNsql> byNameQuery = em.createQuery(byName);
		List<CodeServerWorkspaceNsql> entities = byNameQuery.getResultList();
		if (entities != null && entities.size() > 0)
			return entities;
		else
			return Collections.emptyList();
	}

	private String normalizeRepoName(String value) {
	    if (value == null) {
	        return null;
	    }

	    String normalized = value.trim().toLowerCase();
	    int slash = normalized.lastIndexOf('/');

	    if (slash >= 0) {
	        normalized = normalized.substring(slash + 1);
	    }

	    if (normalized.endsWith(".git")) {
	        normalized = normalized.substring(0, normalized.length() - 4);
	    }

	    return normalized;
	}

}

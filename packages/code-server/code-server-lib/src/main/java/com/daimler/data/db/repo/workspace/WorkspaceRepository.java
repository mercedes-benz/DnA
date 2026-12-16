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

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.daimler.data.db.entities.CodeServerWorkspaceNsql;

public interface WorkspaceRepository extends JpaRepository<CodeServerWorkspaceNsql, String> {

	@Query(value = "SELECT nextval('workspaceid_seq')", nativeQuery = true)
	Long getNextWorkspaceSeqId();

	@Query(value = "SELECT count(*) > 0 FROM workspace_nsql w "
			+ "WHERE coalesce(lower(w.data->>'status'), '') <> 'deleted' AND EXISTS ( "
			+ "SELECT 1 FROM jsonb_array_elements( "
			+ "CASE WHEN jsonb_typeof(w.data->'projectDetails'->'projectCollaborators') = 'array' "
			+ "THEN w.data->'projectDetails'->'projectCollaborators' ELSE '[]' END "
			+ "|| jsonb_build_array(w.data->'workspaceOwner', w.data->'projectDetails'->'projectOwner')) AS users(info) "
			+ "WHERE ((:userId <> '' AND lower(trim(info->>'id')) = :userId) "
			+ "OR (:email <> '' AND lower(trim(info->>'email')) = :email)) "
			+ "AND lower(coalesce(info->>'isGrafanaOnboarded', info->>'grafanaOnboarded', "
			+ "info->>'grafanaProdOnboarded', info->>'grafanaStagingOnboarded', info->>'grafanaIntOnboarded', '')) = 'true')", nativeQuery = true)
	boolean isGrafanaOnboarded(@Param("userId") String userId, @Param("email") String email);
	
}

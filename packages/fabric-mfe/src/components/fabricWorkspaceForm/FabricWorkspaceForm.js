import classNames from 'classnames';
import React, { useState, useEffect, useRef } from 'react';
import { useForm, FormProvider, Controller } from 'react-hook-form';
import { useHistory } from "react-router-dom";
// styles
import Styles from './fabric-workspace-form.scss';
// import from DNA Container
import Tags from 'dna-container/Tags';
import SelectBox from 'dna-container/SelectBox';
import TypeAheadBox from 'dna-container/TypeAheadBox';
// App components
import Notification from '../../common/modules/uilab/js/src/notification';
import ProgressIndicator from '../../common/modules/uilab/js/src/progress-indicator';
// Utils
import { Envs } from '../../utilities/envs';
// Api
import { hostServer } from '../../server/api';
import { fabricApi} from '../../apis/fabric.api';
import { USER_ROLE } from '../../utilities/constants';

const toLocalDateKey = (date) =>
  `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`;

const toDateKey = (value) => {
  if (typeof value === 'string' && /^\d{4}-\d{2}-\d{2}/.test(value)) return value.slice(0, 10);
  const date = new Date(value);
  return isNaN(date.getTime()) ? null : toLocalDateKey(date);
};

// An inactiveDate before 2000-01-01 (UTC) is a placeholder, not a real inactivation date
const PLACEHOLDER_INACTIVE_DATE_CUTOFF = Date.UTC(2000, 0, 1);
const isPlaceholderInactiveDate = (value) => new Date(value).getTime() < PLACEHOLDER_INACTIVE_DATE_CUTOFF;

const isActiveProject = (project) => {
  if (!project?.inactiveDate || isPlaceholderInactiveDate(project.inactiveDate)) return true;
  const inactiveDateKey = toDateKey(project.inactiveDate);
  return inactiveDateKey === null || inactiveDateKey > toLocalDateKey(new Date());
};

const toActiveProjectOptions = (records) =>
  (records || [])
    .filter(isActiveProject)
    .map((project) => ({ ...project, id: project.projectID, name: project.projectName || project.projectID }));

const FabricWorkspaceForm = ({ workspace, edit, onSave, user}) => {
  let history = useHistory();
  const isFabricAdmin = user?.roles?.find((role) => role?.id === USER_ROLE.FABRICADMIN) !== undefined;
  const isWorkspaceOwner = edit && workspace?.createdBy?.id === user.id;
  const isRestrictedEdit = isFabricAdmin && edit && !isWorkspaceOwner;

  const methods = useForm();
  const {
    register,
    handleSubmit,
    setValue,
    watch,
    control,
    formState: { errors },
  } = methods;

  const [loading, setLoading] = useState(true);

  // lean governance fields
  const [nameOfWorkspace, setNameOfWorkspace] = useState(edit && workspace?.name !== null ? workspace?.name : '');

  const [divisions, setDivisions] = useState([]);
  const [subDivisions, setSubDivisions] = useState([]);
  const [departments, setDepartments] = useState([]);
  const [dataClassificationDropdown, setDataClassificationDropdown] = useState([]);
  const [solutions, setSolutions] = useState([]);
  const [reports, setReports] = useState([]);
  const [fabricTags, setFabricTags] = useState([]);
  const [projectList, setProjectList] = useState([]);
  const [selectedProject, setSelectedProject] = useState(edit && workspace?.projectId ? { projectID: workspace?.projectId } : {});
  const [isProjectNameResolved, setIsProjectNameResolved] = useState(!(edit && workspace?.projectId));
  const selectedDivision = watch('division');

  // const [costCenter, setCostCenter] = useState(edit && workspace?.costCenter !== null ? workspace?.costCenter : '');
  // const [internalOrder, setInternalOrder] = useState(edit && workspace?.internalOrder !== null ? workspace?.internalOrder : '');
  const [division, setDivision] = useState(edit ? (workspace?.divisionId ? workspace?.divisionId + '@-@' + workspace?.division : '0') : '');
  const [subDivision, setSubDivision] = useState(edit ? (workspace?.subDivisionId ? workspace?.subDivisionId + '@-@' + workspace?.subDivision : '0') : '');
  const [description, setDescription] = useState(edit && workspace?.description ? workspace?.description : '');
  const [departmentName, setDepartmentName] = useState(edit && workspace?.department ? [workspace?.department] : []);
  const [typeOfProject, setTypeOfProject] = useState(edit && workspace?.typeOfProject ? workspace?.typeOfProject : '0');
  const [dataClassification, setDataClassification] = useState(edit && workspace?.dataClassification ? workspace?.dataClassification : '0');
  const [PII, setPII] = useState(edit && workspace?.hasPii ? workspace?.hasPii : false);
  const [subscription, setSubscription] = useState(edit && workspace?.subscription ? workspace?.subscription : 'PowerBI');
  const [tags, setTags] = useState(edit && workspace?.tags !== null ? [...workspace.tags] : []);
  const [relatedSolutionsTags, setRelatedSolutionsTags] = useState(edit && workspace?.relatedSolutions !== null ? workspace.relatedSolutions.map(sols => sols.name) : []);
  const [relatedReportsTags, setRelatedReportsTags] = useState(edit && workspace?.relatedReports !== null ? workspace.relatedReports.map(repos => repos.name) : []);
  const [relatedSolutions, setRelatedSolutions] = useState(edit && workspace?.relatedSolutions !== null ? [...workspace.relatedSolutions] : []);
  const [relatedReports, setRelatedReports] = useState(edit && workspace?.relatedReports !== null ? [...workspace.relatedReports] : []);
  const [archerId, setArcherID] = useState(edit && workspace?.archerId ? workspace?.archerId : '');
  const [procedureId, setProcedureID] = useState(edit && workspace?.procedureId ? workspace?.procedureId : '');
  const [termsOfUse, setTermsOfUse] = useState(edit && workspace?.termsOfUse ? [workspace?.termsOfUse] : false);
  const [leanIXList, setLeanIXList] = useState([]);
  const [selectedLeanIX, setSelectedLeanIX] = useState(
    edit && workspace?.appId ? { id: workspace?.appId, ...workspace?.leanIXDetails } : []
  );
  const selectedProjectIdRef = useRef(edit ? workspace?.projectId : undefined);

  // Mirrors the backend: the project's LeanIX resolved via PlanningIT, else the raw value
  const applyProjectLeanIX = (project) => {
    const leanIX = project?.leanIX?.trim();
    if (!leanIX || selectedProjectIdRef.current !== project.projectID) return;
    const applyIfStillSelected = (item) => {
      if (selectedProjectIdRef.current === project.projectID) setSelectedLeanIX(item);
    };
    fabricApi
      .getLeanIX(leanIX)
      .then((res) => {
        const items = res.data?.data || [];
        const match = items.find((item) => item?.id?.toLowerCase() === leanIX.toLowerCase()) || items[0];
        applyIfStillSelected(match || { id: leanIX });
      })
      .catch(() => applyIfStillSelected({ id: leanIX }));
  };

  useEffect(() => {
    ProgressIndicator.show();
    fabricApi.getLovData()
      .then((response) => {
        ProgressIndicator.hide();
        setDataClassificationDropdown(response[0]?.data?.data || []);
        setDivisions(response[1]?.data || []);
        setDepartments(response[2]?.data?.data || []);
        edit && setDivision(workspace?.divisionId !== null ? workspace?.divisionId + '@-@' + workspace?.division : '0');
        SelectBox.defaultSetup();
      })
      .catch((err) => {
        ProgressIndicator.hide();
        if (err?.response?.data?.errors?.length > 0) {
          err?.response?.data?.errors.forEach((err) => {
            Notification.show(err?.message || 'Something went wrong.', 'alert');
          });
        } else {
          Notification.show(err?.message || 'Something went wrong.', 'alert');
        }
      });
    //eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    if (!edit || !workspace?.projectId) return;
    fabricApi
      .searchProjectDetails(workspace.projectId)
      .then((res) => {
        const match = toActiveProjectOptions(res.data?.records).find(
          (project) => project.projectID === workspace.projectId,
        );
        if (match) {
          setSelectedProject((prev) => (prev?.projectID === workspace.projectId ? match : prev));
          applyProjectLeanIX(match);
        }
      })
      .catch(() => {})
      .finally(() => setIsProjectNameResolved(true));
    //eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    if (selectedLeanIX.id) {
      setValue('leanIX', {
        appId: selectedLeanIX.id,
        leanIXDetails: {
          objectState: selectedLeanIX.ObjectState,
          appReferenceStr: selectedLeanIX.appReferenceStr,
          name: selectedLeanIX.name,
          providerOrgDeptid: selectedLeanIX.providerOrgDeptid,
          providerOrgId: selectedLeanIX.providerOrgId,
          providerOrgRefstr: selectedLeanIX.providerOrgRefstr,
          providerOrgShortname: selectedLeanIX.providerOrgShortname,
          shortName: selectedLeanIX.shortName,
        },
      });
    }
  }, [selectedLeanIX, setValue]);

  // subscription radios are disabled for non-admins on edit, so keep the form state in sync
  useEffect(() => {
    setValue('subscription', subscription, { shouldValidate: false });
  }, [subscription, setValue]);

  useEffect(() => {
    ProgressIndicator.show();
    fabricApi.getAllSolutions()
      .then((res) => {
        ProgressIndicator.hide();
        const solutionsTemp = res?.data?.data?.solutions?.records.map((rec) => { return {id: rec.id, name: rec.productName}});
        setSolutions([...solutionsTemp]);
        setLoading(false);
      })
      .catch((err) => {
        ProgressIndicator.hide();
        Notification.show(err?.message || 'Something went wrong.', 'alert');
      });
    //eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    ProgressIndicator.show();
    fabricApi.getAllReports()
      .then((res) => {
        ProgressIndicator.hide();
        const reportsTemp = res?.data?.records.map((rec) => { return {id: rec.id, name: rec.productName}});
        setReports([...reportsTemp]);
      })
      .catch((err) => {
        ProgressIndicator.hide();
        Notification.show(err?.message || 'Something went wrong.', 'alert');
      });
    //eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    ProgressIndicator.show();
    fabricApi.getAllTags()
      .then((res) => {
        ProgressIndicator.hide();
        const tagList = res?.data?.map((tag) => {return { id: tag.id, name: tag.name}});
        setFabricTags([...tagList]);
      })
      .catch((err) => {
        ProgressIndicator.hide();
        Notification.show(err?.message || 'Failed to fetch tags', 'alert');
      });
  }, []);


  useEffect(() => {
    const divId = division.includes('@-@') ? division.split('@-@')[0] : division;
    if (divId && divId!=='0' ) {
      ProgressIndicator.show();
      hostServer.get('/subdivisions/' + divId)
        .then((res) => { 
          setSubDivisions(res?.data || []);
          SelectBox.defaultSetup();
          ProgressIndicator.hide();
        }).catch(() => {
          ProgressIndicator.hide();
        });
    } else {
      setSubDivisions([]);
    }
    //eslint-disable-next-line react-hooks/exhaustive-deps
  }, [division]);

  useEffect(() => {
    SelectBox.defaultSetup(true);
  }, [typeOfProject]);

  useEffect(() => {
    divisions.length > 0 && 
    edit && setDivision(workspace?.divisionId !== null ? workspace?.divisionId + '@-@' + workspace?.division : '0');
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [divisions]);

  useEffect(() => {
    subDivisions.length > 0 &&
    edit && setSubDivision(workspace?.subDivisionId !== null ? workspace?.subDivisionId + '@-@' + workspace?.subDivision : '0');
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [subDivisions]);

  useEffect(() => {
    SelectBox.defaultSetup();
  }, [division, subDivision]);

  useEffect(() => {
    setValue('department', departmentName[0]);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [departmentName[0]]);

  useEffect(() => {
    SelectBox.defaultSetup();
  }, []);

  const onRelatedSolutionsChange = (selectedTags) => {
    const tempSolutions = solutions.filter(solution => {
      if(selectedTags.includes(solution.name)) {
        return solution;
      }
    });
    setRelatedSolutions([...tempSolutions]);
    setRelatedSolutionsTags(tempSolutions.map(sol => sol.name));
  }

  const onRelatedReportsChange = (selectedTags) => {
    const tempReports = reports.filter(report => {
      if(selectedTags.includes(report.name)) {
        return report;
      }
    });
    setRelatedReports([...tempReports]);
    setRelatedReportsTags(tempReports.map(rep => rep.name));
  }

  const handleLeanIXSearch = (searchTerm, showSpinner) => {
    if (searchTerm.length > 3) {
      showSpinner(true);
      fabricApi
        .getLeanIX(searchTerm)
        .then((res) => {
          setLeanIXList(res.data.data || []);
          showSpinner(false);
        })
        .catch((e) => {
          showSpinner(false);
          Notification.show(
            e.response?.data?.errors?.[0]?.message || 'Error while fethcing planning IT list.',
            'alert',
          );
        });
    }
  };
  
  const filteredProjects = projectList.length === 0 ? null : projectList;
  // A project known only by ID (edit mode, lookup pending or not found) keeps LeanIX locked, as the backend may still apply its LeanIX
  const isLeanIXDisabled = Boolean(
    selectedProject?.projectID && (selectedProject?.leanIX?.trim() || !selectedProject?.projectName),
  );
  
  
  const handleProjectSearch = (searchTerm, showSpinner) => {
    if (searchTerm.length > 2) {
      showSpinner(true);
      fabricApi
        .searchProjectDetails(searchTerm)
        .then((res) => {
          setProjectList(toActiveProjectOptions(res.data?.records));
          showSpinner(false);
        })
        .catch((e) => {
          showSpinner(false);
          Notification.show(
            e.response?.data?.errors?.[0]?.message || 'Error while fetching project list.',
            'alert',
          );
        });
    }
  };

  const handleCreateWorkspace = (values) => {
    ProgressIndicator.show();
    const data = {
      name: values.name.trim(),
      tags: tags,
      hasPii: values?.pii,
      subscription: values?.subscription,
      archerId: values?.archerId,
      divisionId: values?.division?.includes('@-@') ? values?.division?.split('@-@')[0] : '',
      division: values?.division?.includes('@-@') ? values?.division?.split('@-@')[1] : '',
      subDivisionId: values?.subDivision?.includes('@-@') ? values?.subDivision?.split('@-@')[0] : '',
      subDivision: values?.subDivision?.includes('@-@') ? values?.subDivision?.split('@-@')[1] : '',
      description: values?.description.trim(),
      department: departmentName[0],
      procedureId: values?.procedureId,
      termsOfUse: values?.termsOfUse,
      typeOfProject: values?.typeOfProject,
      dataClassification: values?.dataClassification,
      // costCenter: values?.costCenter.trim(),
      // internalOrder: values?.internalOrder.trim(),
      relatedSolutions: relatedSolutions,
      relatedReports: relatedReports,
      projectId: values?.projectDetails || null,
      ...(values.leanIX || {})
    };
    fabricApi.createFabricWorkspace(data).then((res) => {
      ProgressIndicator.hide();
      history.push(`/workspace/${res.data.data.id}`);
      Notification.show('Fabric Workspace successfully created');
      const errors = res?.data?.responses?.errors || [];
      const warnings = res?.data?.responses?.warnings || [];
      if (errors.length > 0) {
        errors.forEach((err) => Notification.show(err?.message || 'An error occurred', 'alert'));
      } else if (warnings.length > 0) {
        warnings.forEach((warn) => Notification.show(warn?.message || 'A warning occurred', 'warning'));
      }
    }).catch(error => {
      ProgressIndicator.hide();
      Notification.show(
        error?.response?.data?.response?.errors?.[0]?.message || error?.response?.data?.response?.warnings?.[0]?.message || error?.response?.data?.responses?.errors?.[0]?.message || 'Error while creating fabric workspace',
        'alert',
      );
    });
  };
  const handleEditWorkspace = (values) => {
    const data = {
      name: values.name.trim(),
      tags: tags,
      hasPii: values?.pii,
      subscription: values?.subscription,
      archerId: values?.archerId,
      divisionId: values?.division?.includes('@-@') ? values?.division?.split('@-@')[0] : '',
      division: values?.division?.includes('@-@') ? values?.division?.split('@-@')[1] : '',
      subDivisionId: values?.subDivision?.includes('@-@') ? values?.subDivision?.split('@-@')[0] : '',
      subDivision: values?.subDivision?.includes('@-@') ? values?.subDivision?.split('@-@')[1] : '',
      description: values?.description.trim(),
      department: departmentName[0],
      procedureId: values?.procedureId,
      termsOfUse: values?.termsOfUse,
      typeOfProject: values?.typeOfProject,
      dataClassification: values?.dataClassification,
      // costCenter: values?.costCenter.trim(),
      // internalOrder: values?.internalOrder.trim(),
      relatedSolutions: relatedSolutions,
      relatedReports: relatedReports,
      projectId: values?.projectDetails || null,
      ...(values.leanIX || {})
    }
    ProgressIndicator.show();
    fabricApi.updateFabricWorkspace(workspace.id, data).then((res) => {
      ProgressIndicator.hide();
      Notification.show('Fabric workspace successfully updated');
      const errors = res?.data?.responses?.errors || [];
      const warnings = res?.data?.responses?.warnings || [];
      if (errors.length > 0) {
        errors.forEach((err) => Notification.show(err?.message || 'An error occurred', 'alert'));
      } else if (warnings.length > 0) {
        warnings.forEach((warn) => Notification.show(warn?.message || 'A warning occurred', 'warning'));
      }
      onSave();
    }).catch(error => {
      ProgressIndicator.hide();
      const catchErrors = error?.response?.data?.responses?.errors || error?.response?.data?.response?.errors || [];
      const catchWarnings = error?.response?.data?.responses?.warnings || error?.response?.data?.response?.warnings || [];
      if (catchErrors.length > 0) {
        catchErrors.forEach((err) => Notification.show(err?.message || 'An error occurred', 'alert'));
      } else if (catchWarnings.length > 0) {
        catchWarnings.forEach((warn) => Notification.show(warn?.message || 'A warning occurred', 'warning'));
      } else {
        Notification.show('Error while updating fabric workspace', 'alert');
      }
    });
  };
  


  return (
    <>
      <FormProvider {...methods}>
        <div className={classNames(Styles.form)}>
          <div className={Styles.formHeader}>
            <h3>{edit ? 'Edit' : 'Create'} your Fabric Workspace</h3>
            <p>{edit ? 'Edit the information and save!' : 'Enter the information to start creating!'}</p>
          </div>
          <div className={Styles.flex}>
            <div className={Styles.col2}>
              <div className={
                    classNames(
                      'input-field-group include-error',
                      errors?.typeOfProject?.message ? 'error' : ''
                  )}
              >
                <label className={'input-label'}>
                  Type of Project <sup>*</sup>
                </label>
                <div className={classNames('custom-select')}>
                  <select id="reportStatusField"
                    defaultValue={typeOfProject}
                    {...register('typeOfProject', {
                      required: '*Missing entry',
                      validate: (value) => value !== '0' || '*Missing entry',
                      onChange: (e) => { setTypeOfProject(e.target.value) }
                    })}
                  >
                    <option id="typeOfProjectOption" value={0}>
                      Choose
                    </option>
                    {(!edit || workspace?.typeOfProject === 'Playground') && <option value={'Playground'}>Playground</option>}
                    <option value={'Proof of Concept'}>Proof of Concept</option>
                    <option value={'Production'}>Production</option>
                  </select>
                </div>
                <p style={{ color: 'var(--color-orange)' }}
                  className={classNames((typeOfProject !== 'Playground' ? ' hide' : ''))}><i className="icon mbc-icon alert circle"></i> Playground workspaces are deleted after 2 months of not being used.</p>
                <span className={classNames('error-message', errors?.typeOfProject?.message ? '' : 'hide')}>
                  {errors?.typeOfProject?.message}
                </span>
              </div>
            </div>
            <div className={Styles.col2}>
              <div className={classNames('input-field-group include-error', errors?.name ? 'error' : '')}>
                <label className={'input-label'}>
                  Name of Workspace <sup>*</sup>
                </label>
                <input
                  type="text"
                  className={'input-field'}
                  id="workspaceName"
                  placeholder="Type here"
                  autoComplete="off"
                  maxLength={256}
                  defaultValue={nameOfWorkspace}
                  disabled={isRestrictedEdit}
                  {...register('name', { required: '*Missing entry', pattern: /^(?!Admin monitoring$)(?!^\s+$)[\w\d-_]+$/, onChange: (e) => { setNameOfWorkspace(e.target.value) } })}
                />
                <span className={'error-message'}>{errors?.name?.message}{errors.name?.type === 'pattern' && 'Workspace names must contain alphanumeric characters only - and _ are allowed. \'Admin monitoring\' name and spaces are not allowed.'}</span>
              </div>
            </div>
            <div className={Styles.col}>
              <div className={classNames('input-field-group include-error area', errors.description ? 'error' : '')}>
                <label id="description" className="input-label" htmlFor="description">
                  Description <sup>*</sup>
                </label>
                <textarea
                  id="description"
                  className={'input-field-area'}
                  type="text"
                  defaultValue={description}
                  disabled={isRestrictedEdit}
                  rows={50}
                  {...register('description', { required: '*Missing entry', pattern: /^(?!\s+$)(\s*\S+\s*)+$/, onChange: (e) => { setDescription(e.target.value) } })}
                />
                <span className={'error-message'}>{errors?.description?.message}{errors.description?.type === 'pattern' && `Spaces (and special characters) not allowed as field value.`}</span>
              </div>
            </div>  
            <div className={Styles.col}>
              <div className={classNames('input-field-group')}>
                <Controller
                  control={control}
                  name="projectDetails"
                  defaultValue={edit && workspace?.projectId ? workspace.projectId : ''}
                  rules={{
                    required: false,
                  }}
                  render={({ field }) => (
                    <TypeAheadBox
                      label={'Project Details (Recommended for Billing Purpose)'}
                      placeholder={'Search Project Name'}
                      defaultValue={
                        selectedProject?.projectName || (isProjectNameResolved ? selectedProject?.projectID : '')
                      }
                      list={filteredProjects}
                      setSelected={(selectedProject) => {
                        setSelectedProject(selectedProject || {});
                        field.onChange(selectedProject?.projectID || '');
                        selectedProjectIdRef.current = selectedProject?.projectID;
                        applyProjectLeanIX(selectedProject);
                      }}
                      onInputChange={(value, showSpinner) =>
                        handleProjectSearch(value, showSpinner, selectedDivision)
                      }
                      required={false}
                      showError={errors.projectDetails?.message}
                      render={(item) => {
                        const stakeholderIds = item?.stakeholders?.map((s) => s.userID).join(', ') || '—';
                        const tagValues = item?.tags?.map((t) => t.value).join(', ') || '—';

                        return (
                          <div className={Styles.optionContainer}>
                            <div className={Styles.optionHeader}>
                              <span className={Styles.optionText}>
                                {item.projectName}
                              </span>
                            </div>
                            {item?.division && (
                              <div className={Styles.optionSubText}>
                                <strong>Division:</strong> {item.division}
                              </div>
                            )}
                            {stakeholderIds !== '—' && (
                              <div className={Styles.optionSubText}>
                                <strong>Stakeholders:</strong> {stakeholderIds}
                              </div>
                            )}
                            {tagValues !== '—' && (
                              <div className={Styles.optionSubText}>
                                <strong>Tags:</strong> {tagValues}
                              </div>
                            )}
                          </div>
                        );
                      }}
                    />
                  )}
                />
              </div>
            </div>
            {/* <div className={Styles.col2}>
              <div className={classNames('input-field-group include-error', errors?.costCenter ? 'error' : '')}>
                  <label className={'input-label'}>
                    Cost Center 
                  </label>
                  <div>
                    <input
                      type="text"
                      className={'input-field'}
                      id="costCenter"
                      placeholder="Type here"
                      autoComplete="off"
                      maxLength={256}
                      defaultValue={costCenter}
                      {...register('costCenter', { pattern: /^(?!^\s+$)[\w\d -]+$/g, onChange: (e) => { setCostCenter(e.target.value) } })}
                    />
                    <span className={'error-message'}>{errors?.costCenter?.message}{errors.costCenter?.type === 'pattern' && `Spaces (and special characters) not allowed as field value.`}</span>
                  </div>
                </div>
            </div>
            <div className={Styles.col2}>
              <div className={classNames('input-field-group', errors?.internalOrder ? 'error' : '')}>
                  <label className={'input-label'}>
                    Internal Order 
                  </label>
                  <div>
                    <input
                      type="text"
                      className={'input-field'}
                      id="internalOrder"
                      placeholder="Type here"
                      autoComplete="off"
                      maxLength={256}
                      defaultValue={internalOrder}
                      {...register('internalOrder', { pattern: /^(?!^\s+$)[\w\d -]+$/g, onChange: (e) => { setInternalOrder(e.target.value) } })}
                    />
                    <span className={'error-message'}>{errors?.internalOrder?.message}{errors.internalOrder?.type === 'pattern' && `Spaces not allowed as field value..`}</span>
                  </div>
                </div>
            </div>  */}
            {(typeOfProject !== 'Playground' && typeOfProject !== 'Proof of Concept') && 
              (
                <div className={Styles.col2}>
                  <div className={classNames('input-field-group')}>
                  <Controller
                    control={control}
                    name="leanIX"
                    rules={{
                      required: false,
                    }}
                    render={({ field }) => (
                        <TypeAheadBox
                          label={'LeanIX App-ID'}
                          placeholder={'Select App-ID (Enter minimum 4 characters)'}
                          defaultValue={selectedLeanIX.id}
                          list={leanIXList}
                          disabled={isLeanIXDisabled}
                          setSelected={(selectedTags) => {
                            const leanIXData = {
                              appId: selectedTags.id,
                              leanIXDetails: {
                                objectState: selectedTags.ObjectState,
                                appReferenceStr: selectedTags.appReferenceStr,
                                name: selectedTags.name,
                                providerOrgDeptid: selectedTags.providerOrgDeptid,
                                providerOrgId: selectedTags.providerOrgId,
                                providerOrgRefstr: selectedTags.providerOrgRefstr,
                                providerOrgShortname: selectedTags.providerOrgShortname,
                                shortName: selectedTags.shortName,
                              },
                            };
                            setSelectedLeanIX(selectedTags || {});
                            field.onChange(leanIXData);
                          }}
                          onInputChange={handleLeanIXSearch}
                          required={false}
                          showError={errors.leanIX?.message}
                          render={(item) => (
                            <div className={Styles.optionContainer}>
                              <div>
                                <span className={Styles.optionText}>
                                  {item?.id} {item.shortName ? `(${item?.shortName})` : null}
                                </span>
                                <span className={Styles.suggestionListBadge}>{item?.providerOrgShortname}</span>
                              </div>
                              <span className={Styles.optionText}>{item?.name}</span>
                            </div>
                          )}
                        />
                      )}
                  />
                  </div>
                </div>
              )
            }
            {typeOfProject !== 'Playground' && 
              <>
                <div className={Styles.col2}>
                  <div className={classNames('input-field-group', loading ? Styles.disabledTags : '')}>
                    <Tags
                      title={'Related Solutions'}
                      max={100}
                      chips={relatedSolutionsTags}
                      tags={solutions.length > 0 ? solutions : []}
                      setTags={onRelatedSolutionsChange}
                      isMandatory={false}
                      placeholder={loading ? 'Loading...' : 'Type here'}
                    />
                  </div>
                </div>
                <div className={Styles.col2}>
                  <div className={classNames('input-field-group')}>
                    <Tags
                      title={'Related Reports'}
                      max={100}
                      chips={relatedReportsTags}
                      tags={reports}
                      setTags={onRelatedReportsChange}
                      isMandatory={false}
                    />
                  </div>
                </div>
              </>
            }
            <div className={Styles.col2}>
              <div
                className={classNames(
                  'input-field-group include-error',
                  errors?.division?.message ? 'error' : '',
                )}
              >
                <label className={'input-label'}>
                  Division <sup>*</sup>
                </label>
                <div className={classNames('custom-select')}>
                  <select
                    id="divisionField"
                    defaultValue={division}
                    value={division}
                    {...register('division', {
                      required: '*Missing entry',
                      validate: (value) => value !== '0' || '*Missing entry',
                      onChange: (e) => { setDivision(e.target.value) }
                    })}
                  >
                    <option id="divisionOption" value={0}>
                      Choose
                    </option>
                    {divisions?.map((obj) => {
                      return (
                        <option id={obj.name + obj.id} key={obj.id} value={obj.id + '@-@' + obj.name}>
                          {obj.name}
                        </option>
                      )
                    })}
                  </select>
                </div>
                <span className={classNames('error-message', errors?.division?.message ? '' : 'hide')}>
                  {errors?.division?.message}
                </span>
              </div>
            </div>
            <div className={Styles.col2}>
              <div className={'input-field-group'}>
                <label className={'input-label'}>
                  Sub Division
                </label>
                <div className={classNames('custom-select')}>
                  <select id="subDivisionField"
                    defaultValue={subDivision}
                    value={subDivision}
                    required={false}
                    {...register('subDivision', {
                      onChange: (e) => { setSubDivision(e.target.value) }
                    })}
                  >
                    {subDivisions?.some((item) => item.id === '0' && item.name === 'None') ? (
                      <option id="subDivisionDefault" value={0}>
                        None
                      </option>
                    ) : (
                      <>
                        <option id="subDivisionDefault" value={0}>
                          Choose
                        </option>
                        {subDivisions?.map((obj) => (
                          <option id={obj.name + obj.id} key={obj.id} value={obj.id + '@-@' + obj.name}>
                            {obj.name}
                          </option>
                        ))}
                      </>
                    )}
                  </select>
                </div>
              </div>
            </div>
            <div className={Styles.col2}>
              <div
                className={classNames(
                  'input-field-group include-error',
                  Object.keys(errors).length > 0 && (departmentName.length === 0 ? 'error' : ''),
                )}
              >
                <Tags
                  title={'Department'}
                  max={1}
                  chips={departmentName}
                  tags={departments}
                  setTags={(selectedTags) => {
                    let dept = selectedTags?.map((item) => item.toUpperCase());
                    setDepartmentName(dept);
                  }}
                  isMandatory={true}
                  showMissingEntryError={Object.keys(errors).length > 0 && departmentName.length === 0}
                />
                {/* workaround for validating department Tags field */}
                <input type={'hidden'} defaultValue={departmentName[0]} value={departmentName[0]} {...register('department', {required: '*Missing entry'})} />
              </div>
            </div>
            <div className={Styles.col2}>
              {typeOfProject !== 'Playground' &&
                <div className={'input-field-group'}>
                  <Tags
                    title={'Tags'}
                    max={100}
                    chips={tags}
                    tags={fabricTags}
                    setTags={(selectedTags) => {
                      let tag = selectedTags?.map((item) => item.toUpperCase().trim());
                      setTags(tag);
                    }}
                    isMandatory={false}
                  />
                </div>
              }
            </div>
            <div className={Styles.col2}>
              <div
                className={classNames(
                  'input-field-group include-error',
                  errors?.dataClassification?.message ? 'error' : '',
                )}
              >
                <label className={'input-label'}>
                  Data Classification <sup>*</sup>
                </label>
                <div className={classNames('custom-select')}>
                  <select
                    id="classificationField"
                    defaultValue={dataClassification}
                    value={workspace?.dataClassification}
                    {...register('dataClassification', {
                      required: '*Missing entry',
                      validate: (value) => value !== '0' || '*Missing entry',
                      onChange: (e) => { setDataClassification(e.target.value) }
                    })}
                  >

                    <option id="classificationOption" value={0}>Choose</option>
                    {dataClassificationDropdown?.map((item) => (
                      <option
                        id={item.id}
                        key={item.id}
                        value={item.name}
                      >
                        {item.name}
                      </option>
                    ))}

                  </select>
                </div>
                <span className={classNames('error-message', errors?.dataClassification?.message ? '' : 'hide')}>
                  {errors?.dataClassification?.message}
                </span>
              </div>
            </div>
            <div className={Styles.col2}>
              <div className={classNames('input-field-group include-error')}>
                <label className={'input-label'}>
                  PII (Personally Identifiable Information) <sup>*</sup>
                </label>
                <div className={Styles.pIIField}>
                  <label className={classNames('radio')}>
                    <span className="wrapper">
                      <input
                        type="radio"
                        className="ff-only"
                        value={true}
                        name="pii"
                        defaultChecked={PII === true}
                        {...register('pii', {
                          required: '*Missing entry',
                          onChange: (e) => { setPII(e.target.value) }
                        })}
                      />
                    </span>
                    <span className="label">Yes</span>
                  </label>
                  <label className={classNames('radio')}>
                    <span className="wrapper">
                      <input
                        type="radio"
                        className="ff-only"
                        value={false}
                        name="pii"
                        defaultChecked={PII === false}
                        {...register('pii', {
                          required: '*Missing entry',
                          onChange: (e) => { setPII(e.target.value) }
                        })}
                      />
                    </span>
                    <span className="label">No</span>
                  </label>
                </div>
              </div>
            </div>
            <div className={Styles.col2}>
              <div className={classNames('input-field-group include-error')}>
                <label className={'input-label'}>
                  Subscription <sup>*</sup>
                </label>
                <div className={Styles.pIIField}>
                  <label className={classNames('radio')}>
                    <span className="wrapper">
                      <input
                        type="radio"
                        className="ff-only"
                        value="PowerBI"
                        name="subscription"
                        defaultChecked={subscription === 'PowerBI'}
                        disabled={edit && !isFabricAdmin}
                        {...register('subscription', {
                          required: !(edit && !isFabricAdmin) && '*Missing entry',
                          onChange: (e) => { setSubscription(e.target.value) }
                        })}
                      />
                    </span>
                    <span className="label">PowerBI</span>
                  </label>
                  <label className={classNames('radio')}>
                    <span className="wrapper">
                      <input
                        type="radio"
                        className="ff-only"
                        value="Fabric"
                        name="subscription"
                        defaultChecked={subscription === 'Fabric'}
                        disabled={edit && !isFabricAdmin}
                        {...register('subscription', {
                          required: !(edit && !isFabricAdmin) && '*Missing entry',
                          onChange: (e) => { setSubscription(e.target.value) }
                        })}
                      />
                    </span>
                    <span className="label">Fabric</span>
                  </label>
                </div>
              </div>
            </div>
            {typeOfProject !== 'Playground' &&
              <>
                <div className={Styles.col2}>
                  <div className={classNames('input-field-group include-error', errors?.archerId ? 'error' : '')}>
                    <label className={'input-label'}>
                      Archer ID
                    </label>
                    <div>
                      <input
                        type="text"
                        className={classNames('input-field', Styles.workspaceNameField)}
                        id="archerId"
                        placeholder="Type here eg.[INFO-XXXXX]"
                        autoComplete="off"
                        maxLength={55}
                        defaultValue={archerId}
                        disabled={isRestrictedEdit}
                        {...register('archerId', { pattern: /^(INFO)-\d{1,10}$/, onChange: (e) => { setArcherID(e.target.value) } })}
                      />
                      <span className={'error-message'}>{errors.archerId?.type === 'pattern' && 'Archer ID should be of type INFO-XXXXX'}</span>
                    </div>
                  </div>
                </div>
                <div className={Styles.col2}>
                  <div className={classNames('input-field-group include-error', errors?.procedureId ? 'error' : '')}>
                    <label className={'input-label'}>
                      Procedure ID
                    </label>
                    <div>
                      <input
                        type="text"
                        className={classNames('input-field', Styles.workspaceNameField)}
                        id="procedureId"
                        placeholder="Type here eg.[PO-XXXXX / ITPLC-XXXXX]"
                        autoComplete="off"
                        maxLength={55}
                        defaultValue={procedureId}
                        disabled={isRestrictedEdit}
                        {...register('procedureId', { pattern: /^(PO|ITPLC)-\d{1,10}$/, onChange: (e) => { setProcedureID(e.target.value) } })}
                      />
                      <span className={'error-message'}>{errors.procedureId?.type === 'pattern' && 'Procedure ID should be of type PO-XXXXX / ITPLC-XXXXX'}</span>
                    </div>
                  </div>
                </div>
                <div className={Styles.col}>
                  <p className={Styles.warning}>
                    <i className="icon mbc-icon alert circle" /> If you do not have projects mapped under the selected division or have any other queries regarding project creation, please contact our support team at: <a href={`mailto:${Envs.ADA_MAIL}`} target="_blank" rel="noreferrer">{Envs.ADA_MAIL}</a>.
                    &nbsp;<b>Please note:</b> Every workspace must be mapped to a project for billing purposes. If a workspace is not mapped to a project before the 30th day of each month, the workspace creator’s Plant and Cost Center from MB Inside will be used and the workspace will be deleted.
                  </p>
                </div>
              </>
            }
            <div className={Styles.col}>
              <div className={classNames(errors?.termsOfUse?.message ? 'error' : '')}>
                <div className={Styles.termsOfUseContent}>
                  <div>
                    <label className={classNames('checkbox', errors?.termsOfUse?.message ? 'error' : '')}>
                      <span className="wrapper">
                        <input
                          name="write"
                          type="checkbox"
                          className="ff-only"
                          defaultChecked={termsOfUse}
                          {...register('termsOfUse', {
                            required: 'Please agree to terms of use',
                            validate: (value) => {
                              value || 'Please agree to terms of use';
                            },
                            onChange: (e) => { e.target.value === 'on' ? setTermsOfUse(true) : setTermsOfUse(false) }
                          })}
                        />
                      </span>
                    </label>
                  </div>
                  <div
                    className={classNames(Styles.termsOfUseText)}
                    style={{
                        ...(errors?.termsOfUse?.message ? { color: '#e84d47' } : ''),
                    }}
                  >
                    <div dangerouslySetInnerHTML={{ __html: Envs.TOU_HTML }}></div>
                    <sup>*</sup>
                  </div>
                </div>
                <span
                  style={{ marginTop: 0 }}
                  className={classNames('error-message', errors?.termsOfUse?.message ? '' : 'hide')}
                >
                  {errors?.termsOfUse?.message}
                </span>
              </div>
            </div>
          </div>
          <div className={Styles.formFooter}>
            <button
              className="btn btn-tertiary"
              type="button"
              onClick={handleSubmit((values) => {
                  edit ? handleEditWorkspace(values) : handleCreateWorkspace(values);
              })}
            >
              {edit ? 'Save Workspace' : 'Create Workspace'}
            </button>
          </div>
        </div>
      </FormProvider>
    </>
  );
}

export default FabricWorkspaceForm;
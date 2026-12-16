import React, { useState } from 'react';
import classNames from 'classnames';
import Styles from './ContextMenu.scss';
import { Envs } from '../../Utility/envs';
import Modal from 'dna-container/Modal';
import ConfirmModal from 'dna-container/ConfirmModal';
import DoraMetrics from '../doraMetrics/DoraMetrics';
import VaultManagement from '../vaultManagement/VaultManagement';
import DeployAuditLogsModal from '../deployAuditLogsModal/DeployAuditLogsModal';
import ProgressIndicator from '../../common/modules/uilab/js/src/progress-indicator';
import { CodeSpaceApiClient } from '../../apis/codespace.api';
import Notification from '../../common/modules/uilab/js/src/notification';
import {
  buildGitUrl,
  buildGitJobLogViewAWSURL,
} from '../../Utility/utils';
import DeployedAppConfigModal from '../deployedAppConfigModal/DeployedAppConfigModal';
import { needsIntMigration } from '../intMigrationModal/IntMigrationModal';
import {
  GRAFANA_DASHBOARD_PARAMS,
  GRAFANA_DEPLOYMENT_ENVIRONMENTS,
} from '../../Utility/constants';

const ContextMenu = (props) => {
  const codeSpace = props?.codeSpace;
  const projectDetails = codeSpace?.projectDetails;
  const intDeploymentDetails = projectDetails.intDeploymentDetails;
  const prodDeploymentDetails = projectDetails.prodDeploymentDetails;
  const intBuildDetails = projectDetails.intBuildDetails;
  const prodBuildDetails = projectDetails.prodBuildDetails;
  const intDeployedUrl = intDeploymentDetails?.deploymentUrl;
  const prodDeployedUrl = prodDeploymentDetails?.deploymentUrl;

  const [showOnPremStartModal, setShowOnPremStartModal] = useState(false);
  const [showStagingActions, setShowStagingActions] = useState(false);
  const [showProdActions, setShowProdActions] = useState(false);
  const [showDoraMetricsModal, setShowDoraMetricsModal] = useState(false);
  const [showVaultManagementModal, setShowVaultManagementModal] = useState(false);
  const [showAuditLogsModal, setShowAuditLogsModal] = useState(false);
  const [env, setEnv] = useState('');
  const [showRestartModal, setShowRestartModal] = useState(false);
  const [showDeployedAppConfigModal, setShowDeployedAppConfigModal] = useState(false);
  const [isStaging, setIsStaging] = useState(false);
  const [grafanaDashboardUid, setGrafanaDashboardUid] = useState(projectDetails?.grafanaDashboardUid);
  const [grafanaOnboarded, setGrafanaOnboarded] = useState(
    codeSpace?.workspaceOwner?.isGrafanaOnboarded === true,
  );

  const intDeployingInProgress =
    intDeploymentDetails?.lastDeploymentStatus === 'DEPLOY_REQUESTED' ||
    intDeploymentDetails?.lastDeploymentStatus === 'DEPLOYING';

  const prodDeployingInProgress =
    prodDeploymentDetails?.lastDeploymentStatus === 'DEPLOY_REQUESTED' ||
    prodDeploymentDetails?.lastDeploymentStatus === 'DEPLOYING';

  const deployingInProgress = intDeployingInProgress || prodDeployingInProgress;

  const buildInProgress = projectDetails?.lastBuildOrDeployedStatus === 'BUILD_REQUESTED';

  const resourceUsageUrl =
    Envs.MONITORING_DASHBOARD_BASE_URL +
    `codespace-cpu-and-memory-usage?orgId=1&from=now-1h&to=now&var-namespace=${Envs.CODESERVER_NAMESPACE}&var-pod=${codeSpace.workspaceId}&var-container=notebook`;

  // const intDeploymentMigrated = intDeployedUrl?.includes(Envs.CODESPACE_AWS_POPUP_URL);
  // const prodDeploymentMigrated = prodDeployedUrl?.includes(Envs.CODESPACE_AWS_POPUP_URL);

  const isIntNamespaceMigrated = !needsIntMigration(codeSpace);
  const prodCodeDeployFailed = prodDeploymentDetails.lastDeploymentStatus === 'DEPLOYMENT_FAILED' ||
    prodDeploymentDetails.lastDeploymentStatus === 'FAILED';
  const intCodeDeployFailed = intDeploymentDetails.lastDeploymentStatus === 'DEPLOYMENT_FAILED' ||
    intDeploymentDetails.lastDeploymentStatus === 'FAILED';
  const prodCodeBuildFailed = prodBuildDetails.lastDeploymentStatus === 'BUILD_FAILED';
  const intCodeBuildFailed = intBuildDetails.lastDeploymentStatus === 'BUILD_FAILED';

  // A workspace is considered "deployed" if it has a deployment URL
  // (even during re-deploy/restart when status is temporarily not DEPLOYED)
  // or if status is exactly DEPLOYED.
  const intDeployed =
    intDeploymentDetails?.lastDeploymentStatus === 'DEPLOYED' ||
    intDeploymentDetails?.lastDeploymentStatus === 'RESTARTED' ||
    (intDeployedUrl != null && intDeployedUrl !== 'null' && intDeployedUrl !== '');

  const prodDeployed =
    prodDeploymentDetails?.lastDeploymentStatus === 'DEPLOYED' ||
    prodDeploymentDetails?.lastDeploymentStatus === 'RESTARTED' ||
    (prodDeployedUrl != null && prodDeployedUrl !== 'null' && prodDeployedUrl !== '');

  const intAppResourceUsageUrl =
    Envs.MONITORING_DASHBOARD_APP_BASE_URL +
    `codespace-app-cpu-and-memory-usage?orgId=1&var-namespace=${Envs.CODESERVER_APP_NAMESPACE}${isIntNamespaceMigrated ? '-int' : ''}&var-app=${projectDetails?.projectName?.toLowerCase()}-int&var-container=`;
  const prodAppResourceUsageUrl =
    Envs.MONITORING_DASHBOARD_APP_BASE_URL +
    `codespace-app-cpu-and-memory-usage?orgId=1&var-namespace=${Envs.CODESERVER_APP_NAMESPACE}&var-app=${projectDetails?.projectName?.toLowerCase()}-prod&var-container=`;

  const collaborator = codeSpace.projectDetails?.projectCollaborators?.find((collaborator) => {
    return collaborator?.id === props?.userInfo?.id;
  });
  const isOwner = codeSpace.projectDetails?.projectOwner?.id === props.userInfo.id || collaborator?.isAdmin;

  const intSecuredWithOneApi = intDeploymentDetails?.oneApiVersionShortName?.length || false;
  const prodSecuredWithOneApi = prodDeploymentDetails?.oneApiVersionShortName?.length || false;

  const onRestart = (env) => {
    ProgressIndicator.show();
    CodeSpaceApiClient.restartDeployments(codeSpace?.id, env)
      .then((res) => {
        if (res.data.success === 'SUCCESS') {
          ProgressIndicator.hide();
          Notification.show('Restart requested successfully');
        } else {
          ProgressIndicator.hide();
          Notification.show(
            'Error in Restarting deployed application. Please try again later.\n' + res?.data?.errors[0]?.message,
            'alert',
          );
        }
      })
      .catch((err) => {
        ProgressIndicator.hide();
        Notification.show(
          'Error in Restarting deployed application. Please try again later.\n' +
            err?.response?.data?.errors[0]?.message,
          'alert',
        );
      });
    setShowRestartModal(false);
  };

  const RestartContent = (
    <div>
      <h3>Are you sure you want to restart your deployed application?</h3>
      <p>Note: Please refresh and check the application restart status under action audit logs.</p>
    </div>
  );

  const onShowOnPremStartModal = (
    <div>
      <p>
        Click on the Start button to start your workspace incase the link is inaccessible. If you have already started
        before then access your workspace through the link provided. Please note that the link may take some time to be
        accessible after the start.
      </p>
      <div className={Styles.manualStart}>
        <div>
          <button
            className={classNames('btn btn-tertiary')}
            onClick={() => {
              props.onStartStopCodeSpace(codeSpace, props.handleServerStatusAndProgress, 'DHC-CaaS', true);
            }}
          >
            Start your old workspace
          </button>
        </div>
        <div>
          <a
            target="_blank"
            href={
              Envs.CODESPACE_OIDC_POPUP_URL +
              'user/' +
              codeSpace?.workspaceOwner?.id.toLowerCase() +
              '/' +
              codeSpace?.workspaceId +
              '/?folder=/home/coder/app'
            }
            rel="noreferrer"
          >
            Your old workspace URL
          </a>
        </div>
      </div>
    </div>
  );

  const handleOpenDoraMetrics = () => {
    setShowDoraMetricsModal(true);
  };

  const handleApplicationLogsClick = (deploymentEnvironment) => {
    const environment = deploymentEnvironment === GRAFANA_DEPLOYMENT_ENVIRONMENTS.PROD
      ? GRAFANA_DEPLOYMENT_ENVIRONMENTS.PROD
      : GRAFANA_DEPLOYMENT_ENVIRONMENTS.INT;
    const projectName = projectDetails?.projectName;
    const dashboardHost = Envs.GRAFANA_DASHBOARD_BASE_URL?.replace(/\/$/, '');
    const appName = projectName ? `${projectName.toLowerCase()}-${environment}` : '';
    const namespace = environment === GRAFANA_DEPLOYMENT_ENVIRONMENTS.INT
      ? `${Envs.CODESERVER_APP_NAMESPACE}-int`
      : Envs.CODESERVER_APP_NAMESPACE;

    const withEnvironmentParams = (dashboardUrl) => {
      if (!dashboardUrl) return '';

      try {
        const url = new URL(dashboardUrl, window.location.origin);
        url.searchParams.set('orgId', Envs.GRAFANA_ORG_ID);
        url.searchParams.set('from', GRAFANA_DASHBOARD_PARAMS.FROM);
        url.searchParams.set('to', GRAFANA_DASHBOARD_PARAMS.TO);
        url.searchParams.set('timezone', GRAFANA_DASHBOARD_PARAMS.TIMEZONE);
        url.searchParams.set('var-app', appName);
        url.searchParams.set('var-namespace', namespace);
        url.searchParams.set('var-search', GRAFANA_DASHBOARD_PARAMS.SEARCH);
        return url.toString();
      } catch (error) {
        console.log('Invalid Grafana dashboard URL:', error);
        return '';
      }
    };

    const openDashboard = (dashboardUid, dashboardTab) => {
      const dashboardUrl = dashboardHost && dashboardUid && projectName
        ? `${dashboardHost}/d/${encodeURIComponent(dashboardUid)}/${encodeURIComponent(projectName.toLowerCase())}`
        : '';

      const finalDashboardUrl = withEnvironmentParams(dashboardUrl);

      if (!finalDashboardUrl) {
        dashboardTab?.close();
        Notification.show('Grafana dashboard URL is unavailable. Please try again.', 'alert');
        return;
      }

      if (dashboardTab) {
        dashboardTab.location.href = finalDashboardUrl;
        return;
      }

      if (!window.open(finalDashboardUrl, '_blank')) {
        Notification.show('The Grafana dashboard popup was blocked. Please allow popups and try again.', 'alert');
      }
    };

    const existingDashboardUid = projectDetails?.grafanaDashboardUid || grafanaDashboardUid;
    const needsGrafanaOnboarding = !isGrafanaOnboarded || !existingDashboardUid;

    if (!needsGrafanaOnboarding) {
      openDashboard(existingDashboardUid);
      return;
    }

    // Open synchronously from the click handler so the browser does not block
    // navigation after the onboarding request resolves.
    const dashboardTab = window.open('', '_blank');
    if (dashboardTab) {
      dashboardTab.document.title = 'Grafana';
      dashboardTab.document.body.textContent = 'Preparing your Grafana dashboard, please wait...';
    }
    CodeSpaceApiClient.submitGrafanaDashboardRequest({
      project_name: projectName,
      'user_emails[]': props?.userInfo?.email ? [props.userInfo.email] : [],
      'workspace_ids[]': codeSpace?.workspaceId ? [codeSpace.workspaceId] : [],
    })
      .then((response) => {
        console.log('Grafana dashboard API response:', response);

        const dashboardData = response?.data;
        const dashboardUid = dashboardData?.dashboard_uid;
        const isOnboarded =
          dashboardData?.isGrafanaOnboarded === true ||
          dashboardData?.is_onboarded === true ||
          dashboardData?.onboarded === true ||
          Boolean(dashboardUid);

        if (dashboardUid) {
          projectDetails.grafanaDashboardUid = dashboardUid;
          setGrafanaDashboardUid(dashboardUid);
        }

        if (isOnboarded && codeSpace?.workspaceOwner) {
          codeSpace.workspaceOwner.isGrafanaOnboarded = true;
          setGrafanaOnboarded(true);
        }

        if (dashboardUid) {
          openDashboard(dashboardUid, dashboardTab);
        } else if (dashboardData?.dashboard_url) {
          const finalDashboardUrl = withEnvironmentParams(dashboardData.dashboard_url);
          if (!finalDashboardUrl) {
            dashboardTab?.close();
            Notification.show('Grafana dashboard URL is unavailable. Please try again.', 'alert');
            return;
          }

          if (!dashboardTab) {
            Notification.show('The Grafana dashboard popup was blocked. Please allow popups and try again.', 'alert');
          } else {
            dashboardTab.location.href = finalDashboardUrl;
          }
        } else {
          dashboardTab?.close();
          Notification.show('Grafana dashboard URL is unavailable. Please try again.', 'alert');
        }

        if (isOnboarded) {
          props.onGetCodespaceData?.();
        }
      })
      .catch((error) => {
        console.log('Grafana dashboard API error:', error);
        dashboardTab?.close();
        Notification.show('Grafana dashboard URL is unavailable. Please try again.', 'alert');
      });
  };

  const securedWithIAMContent = (
    <svg
      xmlns="http://www.w3.org/2000/svg"
      stroke="#00adef"
      fill="#00adef"
      strokeWidth="0"
      viewBox="0 0 30 30"
      width="15px"
      height="15px"
    >
      {' '}
      <path d="M 15 2 C 11.145666 2 8 5.1456661 8 9 L 8 11 L 6 11 C 4.895 11 4 11.895 4 13 L 4 25 C 4 26.105 4.895 27 6 27 L 24 27 C 25.105 27 26 26.105 26 25 L 26 13 C 26 11.895 25.105 11 24 11 L 22 11 L 22 9 C 22 5.2715823 19.036581 2.2685653 15.355469 2.0722656 A 1.0001 1.0001 0 0 0 15 2 z M 15 4 C 17.773666 4 20 6.2263339 20 9 L 20 11 L 10 11 L 10 9 C 10 6.2263339 12.226334 4 15 4 z" />
    </svg>
  );

  const navigateSecurityConfig = () => {
    if (projectDetails?.publishedSecuirtyConfig) {
        window.open(`${window.location.pathname}#/codespaces/codespace/publishedSecurityconfig/${props?.codeSpace?.id}?name=${projectDetails?.projectName}?intIAM=${projectDetails?.intDeploymentDetails?.secureWithIAMRequired || false}?intDna=${projectDetails?.intDeploymentDetails?.secureWithDnaRequired || false}?prodIAM=${projectDetails?.prodDeploymentDetails?.secureWithIAMRequired || false}?prodDna=${projectDetails?.prodDeploymentDetails?.secureWithDnaRequired || false}`, '_blank');
        return;
    }
    window.open(`${window.location.pathname}#/codespaces/codespace/securityconfig/${props?.codeSpace?.id}?name=${projectDetails?.projectName}?intIAM=${projectDetails?.intDeploymentDetails?.secureWithIAMRequired || false}?intDna=${projectDetails?.intDeploymentDetails?.secureWithDnaRequired || false}?prodIAM=${projectDetails?.prodDeploymentDetails?.secureWithIAMRequired || false}?prodDna=${projectDetails?.prodDeploymentDetails?.secureWithDnaRequired || false}`, '_blank');
  }

  const isGrafanaOnboarded =
    codeSpace?.workspaceOwner?.isGrafanaOnboarded === true || grafanaOnboarded;

  return (
    <>
      <div
        style={{
          top: props?.contextMenuOffsetTop + 'px',
          left: props?.contextMenuOffsetLeft + 'px',
          zIndex: 5,
        }}
        className={classNames('contextMenuWrapper', Styles.contextMenu, props?.showContextMenu ? '' : 'hide')}
      >
        <ul>
          <li>
            <span
              onClick={() => {
                props.onShowBlueprintModal(codeSpace);
              }}
            >
              Show Blueprint
            </span>
          </li>
          <li>
            <span
              onClick={() => {
                props.onShowBuildModal(codeSpace);
              }}
            >
              Manage Build
            </span>
          </li>
          <li className={classNames((deployingInProgress || buildInProgress) ? 'inactive' : '')}>
            <span
              onClick={() => {
                props.onShowDeployModal(codeSpace);
              }}
            >
              Deploy Code
            </span>
          </li>
          <li>
            <span
              onClick={() => {
                props.setShowContextMenu(false);
                if (props.handleRefresh) {
                  props.handleRefresh();
                }
              }}
            >
              Refresh
            </span>
          </li>
          {projectDetails?.gitRepoName && (
            <li>
              <a target="_blank" href={buildGitUrl(codeSpace.projectDetails?.gitRepoName, codeSpace.isWorkspaceMigratedToGHE)} rel="noreferrer">
                Go to code repo
                <i className="icon mbc-icon new-tab" />
              </a>
            </li>
          )}
          {props?.serverStarted && (
            <li>
              <a target="_blank" href={resourceUsageUrl} rel="noreferrer">
                Workspace Resource Usage
                <i className="icon mbc-icon new-tab" />
              </a>
            </li>
          )}
          {codeSpace.isWorkspaceMigrated && Envs.SHOW_ON_PREM_START && (
            <li>
              <span
                onClick={() => {
                  setShowOnPremStartModal(true);
                }}
              >
                Start on DyP-CaaS On-Prem (manual)
              </span>
            </li>
          )}
          <li>
            <hr />
          </li>
          <li>
            <button
              className={classNames(
                'btn btn-primary',
                Styles.btnOutline,
                !(
                  (codeSpace?.projectDetails?.recipeDetails?.isDeployEnabled && isOwner) ||
                  intDeploymentDetails?.lastDeploymentStatus
                ) && Styles.btnDisabled,
              )}
              onClick={() => {
                setShowStagingActions(!showStagingActions);
              }}
            >
              <div>
                <strong>Staging:</strong> {intDeployingInProgress ? 'Deploying...' : intDeployed ? 'Deployed' : 'No Deployment'}
                <span className={classNames(Styles.metricsTrigger, 'hide')} onClick={handleOpenDoraMetrics}>
                  (DORA Metrics)
                </span>
              </div>
              <div
                ref={props?.stagingWrapperRef}
                className={classNames(Styles.collapseIcon, showStagingActions ? Styles.open : '')}
              >
                {((codeSpace?.projectDetails?.recipeDetails?.isDeployEnabled && isOwner) ||
                  intDeploymentDetails?.lastDeploymentStatus) && (
                  <>
                    <span className={classNames('animation-wrapper', Styles.animationWrapper)}></span>
                    <i className={classNames('icon down-up-flip')}></i>
                  </>
                )}
              </div>
            </button>
          </li>
          {showStagingActions && (
            <>
              {intDeploymentDetails?.lastDeployedBranch && (
                <li style={{ color: 'var(--color-orange)' }}>[Branch - {intDeploymentDetails?.lastDeployedBranch}]</li>
              )}
              {codeSpace?.projectDetails?.recipeDetails?.isDeployEnabled && isOwner && (
                <li>
                  <span
                    onClick={() => {
                      setShowVaultManagementModal(true);
                      setIsStaging(true);
                    }}
                  >
                    Environment variables config
                  </span>
                </li>
              )}
              {codeSpace?.projectDetails?.recipeDetails?.isDeployEnabled && isOwner && (
                <li>
                  <span
                    onClick={() => {
                      setShowDeployedAppConfigModal(true);
                      setIsStaging(true);
                      props.setShowContextMenu(false);
                    }}
                  >
                    Deployed Application Config
                  </span>
                </li>
              )}
              {intBuildDetails?.gitjobRunID && (
                <li>
                  <a
                    target="_blank"
                    href={buildGitJobLogViewAWSURL(intBuildDetails?.gitjobRunID)}
                    rel="noreferrer"
                  >
                    Last Build Logs{' '}
                    {intCodeBuildFailed && <span className={classNames(Styles.error)}>[Failed]</span>}{' '}
                    <i className="icon mbc-icon new-tab" />
                  </a>
                </li>
              )}
              {intDeploymentDetails?.gitjobRunID && !isIntNamespaceMigrated && (
                <li>
                  <a
                    target="_blank"
                    href={buildGitJobLogViewAWSURL(intDeploymentDetails?.gitjobRunID)}
                    rel="noreferrer"
                  >
                    Last Deploy Logs{' '}
                    {intCodeDeployFailed && <span className={classNames(Styles.error)}>[Failed]</span>}{' '}
                    <i className="icon mbc-icon new-tab" />
                  </a>
                </li>
              )}
              {intDeployed && (
                <li>
                  {intSecuredWithOneApi ? (
                    <span className={classNames(Styles.oneAPILink)}>
                      Deployed App URL (oneAPI) <i className="icon mbc-icon new-tab" />
                    </span>
                  ) : (
                    <a href={intDeployedUrl} target="_blank" rel="noreferrer">
                      Deployed App URL {(intDeploymentDetails?.secureWithIAMRequired || intDeploymentDetails?.secureWithDnaRequired)  && securedWithIAMContent}
                      <i className="icon mbc-icon new-tab" />
                    </a>
                  )}
                </li>
              )}
              {intDeploymentDetails?.lastDeploymentStatus && (
                <li>
                  <span
                    style={{ cursor: 'pointer' }}
                    onClick={() =>
                      handleApplicationLogsClick(GRAFANA_DEPLOYMENT_ENVIRONMENTS.INT)
                    }
                  >
                    Application Logs{' '}
                    {!isGrafanaOnboarded && (
                      <span
                        className={Styles.grafanaHelp}
                        tabIndex={0}
                        onClick={(event) => event.stopPropagation()}
                      >
                        ?
                        <span className={Styles.grafanaTooltip}>
                          <i className="icon mbc-icon info" />
                          <span>As this is your first time onboarding to Grafana, please log in once using the link below. After you have successfully logged in, return and click the same link again to continue with the onboarding process.</span>
                        </span>
                      </span>
                    )}{' '}
                    <i className="icon mbc-icon new-tab" />
                  </span>
                </li>
              )}
              {intDeploymentDetails?.lastDeploymentStatus && (
                <li>
                  <span
                    onClick={() => {
                      setShowAuditLogsModal(true);
                      setIsStaging(true);
                    }}
                  >
                    Deploy & Action Audit Logs
                  </span>
                </li>
              )}
              {intDeployed && (
                <li>
                  <span
                    onClick={() => {
                      setEnv('int');
                      setShowRestartModal(true);
                    }}
                  >
                    Restart Deployed Application
                  </span>
                </li>
              )}
              {intDeployed && (
                <li>
                  <a target="_blank" href={intAppResourceUsageUrl} rel="noreferrer">
                    Deployed App Resource Usage
                    <i className="icon mbc-icon new-tab" />
                  </a>
                </li>
              )}
            </>
          )}
          <li>
            <hr />
          </li>
          <li>
            <button
              className={classNames(
                'btn btn-primary',
                Styles.btnOutline,
                !(
                  (codeSpace?.projectDetails?.recipeDetails?.isDeployEnabled && isOwner) ||
                  prodDeploymentDetails?.lastDeploymentStatus
                ) && Styles.btnDisabled,
              )}
              onClick={() => {
                setShowProdActions(!showProdActions);
              }}
            >
              <div>
                <strong>Production:</strong> {prodDeployingInProgress ? 'Deploying...' : prodDeployed ? 'Deployed' : 'No Deployment'}
                <span className={classNames(Styles.metricsTrigger, 'hide')} onClick={handleOpenDoraMetrics}>
                  (DORA Metrics)
                </span>
              </div>
              <div
                ref={props?.prodWrapperRef}
                className={classNames(Styles.collapseIcon, showProdActions ? Styles.open : '')}
              >
                {((codeSpace?.projectDetails?.recipeDetails?.isDeployEnabled && isOwner) ||
                  prodDeploymentDetails?.lastDeploymentStatus) && (
                  <>
                    <span className={classNames('animation-wrapper', Styles.animationWrapper)}></span>
                    <i className={classNames('icon down-up-flip')}></i>
                  </>
                )}
              </div>
            </button>
          </li>
          {showProdActions && (
            <>
              {prodDeploymentDetails?.lastDeployedBranch && (
                <li style={{ color: 'var(--color-orange)' }}>[Branch - {prodDeploymentDetails?.lastDeployedBranch}]</li>
              )}
              {codeSpace?.projectDetails?.recipeDetails?.isDeployEnabled && isOwner && (
                <li>
                  <span
                    onClick={() => {
                      setShowVaultManagementModal(true);
                      setIsStaging(false);
                    }}
                  >
                    Environment variables config
                  </span>
                </li>
              )}
              {codeSpace?.projectDetails?.recipeDetails?.isDeployEnabled && isOwner && (
                <li>
                  <span
                    onClick={() => {
                      setShowDeployedAppConfigModal(true);
                      setIsStaging(false);
                    }}
                  >
                    Deployed Application Config
                  </span>
                </li>
              )}
              {prodBuildDetails?.gitjobRunID && (
                <li>
                  <a
                    target="_blank"
                    href={buildGitJobLogViewAWSURL(prodBuildDetails?.gitjobRunID)}
                    rel="noreferrer"
                  >
                    Last Build Logs{' '}
                    {prodCodeBuildFailed && <span className={classNames(Styles.error)}>[Failed]</span>}{' '}
                    <i className="icon mbc-icon new-tab" />
                  </a>
                </li>
              )}
              {prodDeploymentDetails?.gitjobRunID && (
                <li>
                  <a
                    target="_blank"
                    href={buildGitJobLogViewAWSURL(prodDeploymentDetails?.gitjobRunID)}
                    rel="noreferrer"
                  >
                    Last Deploy Logs{' '}
                    {prodCodeDeployFailed && <span className={classNames(Styles.error)}>[Failed]</span>}{' '}
                    <i className="icon mbc-icon new-tab" />
                  </a>
                </li>
              )}
              {prodDeployed && (
                <li>
                  {prodSecuredWithOneApi ? (
                    <span className={classNames(Styles.oneAPILink)}>
                      Deployed App URL (oneAPI) <i className="icon mbc-icon new-tab" />
                    </span>
                  ) : (
                    <a href={prodDeployedUrl} target="_blank" rel="noreferrer">
                      Deployed App URL {(prodDeploymentDetails?.secureWithIAMRequired || prodDeploymentDetails?.secureWithDnaRequired) && securedWithIAMContent}
                      <i className="icon mbc-icon new-tab" />
                    </a>
                  )}
                </li>
              )}
              {prodDeploymentDetails?.lastDeploymentStatus && (
                <li>
                  <span
                    style={{ cursor: 'pointer' }}
                    onClick={() =>
                      handleApplicationLogsClick(GRAFANA_DEPLOYMENT_ENVIRONMENTS.PROD)
                    }
                  >
                    Application Logs{' '}
                    {!isGrafanaOnboarded && (
                      <span
                        className={Styles.grafanaHelp}
                        tabIndex={0}
                        onClick={(event) => event.stopPropagation()}
                      >
                        ?
                        <span className={Styles.grafanaTooltip}>
                          <i className="icon mbc-icon info" />
                          <span>As this is your first time onboarding to Grafana, please log in once using the link below. After you have successfully logged in, return and click the same link again to continue with the onboarding process.</span>
                        </span>
                      </span>
                    )}{' '}
                    <i className="icon mbc-icon new-tab" />
                  </span>
                </li>
              )}
              {prodDeploymentDetails?.lastDeploymentStatus && (
                <li>
                  <span
                    onClick={() => {
                      setShowAuditLogsModal(true);
                      setIsStaging(false);
                    }}
                  >
                    Deploy & Action Audit Logs
                  </span>
                </li>
              )}
              {prodDeployed && (
                <li>
                  <span
                    onClick={() => {
                      setEnv('prod');
                      setShowRestartModal(true);
                    }}
                  >
                    Restart Deployed Application
                  </span>
                </li>
              )}
              {prodDeployed && (
                <li>
                  <a target="_blank" href={prodAppResourceUsageUrl} rel="noreferrer">
                    Deployed App Resource Usage
                    <i className="icon mbc-icon new-tab" />
                  </a>
                </li>
              )}
            </>
          )}
        </ul>
      </div>
      {showOnPremStartModal && (
        <Modal
          title={'Manual Start'}
          showAcceptButton={false}
          showCancelButton={false}
          modalWidth={'60%'}
          modalStyle={{
            padding: '50px 35px 35px 35px',
            minWidth: 'unset',
            width: '60%',
          }}
          buttonAlignment="center"
          show={showOnPremStartModal}
          content={onShowOnPremStartModal}
          onCancel={() => setShowOnPremStartModal(false)}
        />
      )}
      {showDoraMetricsModal && (
        <Modal
          title={`DORA Metrics for ` + projectDetails.projectName}
          showAcceptButton={true}
          showCancelButton={false}
          modalWidth={'60%'}
          buttonAlignment="right"
          acceptButtonTitle="Ok"
          show={showDoraMetricsModal}
          content={<DoraMetrics />}
          scrollableContent={false}
          onCancel={() => setShowDoraMetricsModal(false)}
          onAccept={() => setShowDoraMetricsModal(false)}
          modalStyle={{
            padding: '50px 35px 35px 35px',
            minWidth: 'unset',
            width: '60%',
          }}
        />
      )}
      {showVaultManagementModal && (
        <Modal
          title={isStaging ? 'Secret Management - Staging' : 'Secret Management - Production'}
          hiddenTitle={false}
          showAcceptButton={false}
          showCancelButton={false}
          acceptButtonTitle="Save"
          onAccept={() => console.log('save')}
          modalWidth={'70%'}
          modalStyle={{ minHeight: '86%' }}
          buttonAlignment="center"
          show={showVaultManagementModal}
          content={<VaultManagement projectName={projectDetails.projectName.toLowerCase()} isStaging={isStaging} />}
          scrollableContent={true}
          onCancel={() => setShowVaultManagementModal(false)}
        />
      )}
      {showAuditLogsModal && (
        <DeployAuditLogsModal
          deployedEnvInfo={isStaging ? 'Staging' : 'Production'}
          show={showAuditLogsModal}
          setShowAuditLogsModal={setShowAuditLogsModal}
          projectName={projectDetails.projectName.toLowerCase()}
          gitRepoName={projectDetails.gitRepoName}
          isWorkspaceMigratedToGHE={codeSpace?.isWorkspaceMigratedToGHE}
        />
      )}
      {showRestartModal && (
        <ConfirmModal
          title={''}
          acceptButtonTitle="Yes"
          cancelButtonTitle="Cancel"
          showAcceptButton={true}
          showCancelButton={true}
          show={showRestartModal}
          content={RestartContent}
          onCancel={() => {
            setEnv('');
            setShowRestartModal(false);
          }}
          onAccept={() => {
            onRestart(env);
            setShowRestartModal(false);
          }}
        />
      )}
      {showDeployedAppConfigModal && (
        <Modal
          title={`Manage ${isStaging ? 'Staging' : 'Production'} Deployed Application Config - ${props?.codeSpace?.projectDetails?.projectName}`}
          hiddenTitle={false}
          showAcceptButton={false}
          showCancelButton={false}
          modalWidth="1200px"
          buttonAlignment="right"
          show={showDeployedAppConfigModal}
          content={
            <DeployedAppConfigModal
              userInfo={props?.codeInfo}
              workspaceId={props?.codeSpace?.id}
              projectName={props?.codeSpace?.projectDetails?.projectName}
              deploymentDetails={isStaging ? props?.codeSpace?.projectDetails?.intDeploymentDetails : props?.codeSpace?.projectDetails?.prodDeploymentDetails}
              securityConfig={props?.codeSpace?.projectDetails?.securityConfig}
              navigateSecurityConfig={navigateSecurityConfig}
              isStaging={isStaging}
              setShowDeployedAppConfigModal={(value) => setShowDeployedAppConfigModal(value)}
              onGetCodespaceData={props?.onGetCodespaceData}
            />
          }
        scrollableContent={true}
        onCancel={() => {setShowDeployedAppConfigModal(false);}}
        />
      )}
    </>
  );
};
export default ContextMenu;

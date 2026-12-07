import classNames from 'classnames';
import React, { useEffect, useState } from 'react';
import { useHistory } from 'react-router-dom';

import Caption from 'dna-container/Caption';
import Modal from 'dna-container/Modal';
import InfoModal from 'dna-container/InfoModal';
import Tags from 'dna-container/Tags';
import TextBox from 'dna-container/TextBox';
import { Notification, ProgressIndicator } from '../../common/modules/uilab/bundle/js/uilab.bundle';
import { CodeSpaceApiClient } from '../../apis/codespace.api';
import { regionalDateAndTimeConversionSolution } from '../../Utility/utils';
import { Envs } from '../../Utility/envs';
import Styles from './DeveloperOptions.scss';

const swaggerUrl = Envs.CODESPACE_PAT_SWAGGER_URL || 'https://api.code-spaces.dev.dna.app.corpintra.net/swagger-ui.html#/external-codespace-controller';

const PAT_PERMISSIONS = [
  { value: 'workspace:read', label: 'Read' },
  { value: 'workspace:deploy:staging', label: 'Deploy staging' },
  { value: 'workspace:deploy:production', label: 'Deploy production' },
  { value: 'workspace:build:manage', label: 'Manage build' },
];

const DeveloperOptions = () => {
  const history = useHistory();
  const [tokens, setTokens] = useState([]);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState(false);
  const [showCreateModal, setShowCreateModal] = useState(false);
  const [showRevealModal, setShowRevealModal] = useState(false);
  const [showRevokeModal, setShowRevokeModal] = useState(false);
  const [showDeleteModal, setShowDeleteModal] = useState(false);
  const [permissions, setPermissions] = useState([]);
  const [comment, setComment] = useState('');
  const [validationError, setValidationError] = useState('');
  const [codeSpaceNameOptions, setCodeSpaceNameOptions] = useState([]);
  const [selectedCodeSpaceNames, setSelectedCodeSpaceNames] = useState([]);
  const [isCodeSpaceMissing, setIsCodeSpaceMissing] = useState(false);
  const [pending, setPending] = useState(false);
  const [revokeVersion, setRevokeVersion] = useState(null);
  const [deleteVersion, setDeleteVersion] = useState(null);
  const [revealedToken, setRevealedToken] = useState('');
  const [sortBy, setSortBy] = useState({ name: 'createdAt', currentSortType: 'desc', nextSortType: 'asc' });
  const [showCodespaceModal, setShowCodespaceModal] = useState(false);
  const [modalCodespaces, setModalCodespaces] = useState([]);
  const [showHowToModal, setShowHowToModal] = useState(false);

  const loadTokens = () => {
    setLoading(true);
    setLoadError(false);
    ProgressIndicator.show();
    CodeSpaceApiClient.getPersonalAccessTokens()
      .then((response) => {
        const list = Array.isArray(response?.data?.data) ? response.data.data : [];
        const normalizedTokens = list.map((token) => ({
          ...token,
          codeSpaces: token.codeSpaceProjectNames || [],
        }));
        setTokens(normalizedTokens);
      })
      .catch((error) => {
        setTokens([]);
        setLoadError(true);
        Notification.show(error?.response?.data?.errors?.[0]?.message || error?.message || 'Unable to load PATs.', 'alert');
      })
      .finally(() => {
        setLoading(false);
        ProgressIndicator.hide();
      });
  };

  const loadCodeSpaceOptions = () => {
    CodeSpaceApiClient.getCodeSpacesList()
      .then((response) => {
        const list = Array.isArray(response?.data) ? response.data : (response?.data?.records || []);
        const names = list
          .map((codeSpace) => codeSpace?.projectDetails?.projectName)
          .filter(Boolean)
          .map((name) => ({ id: name, name }));
        setCodeSpaceNameOptions(names);
      })
      .catch(() => {
        setCodeSpaceNameOptions([]);
      });
  };

  useEffect(() => {
    loadTokens();
    loadCodeSpaceOptions();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const sortByColumn = (propName, sortOrder) => {
    const newSortType = sortOrder === 'asc' ? 'desc' : 'asc';
    const newSortField = {
      name: propName,
      currentSortType: sortOrder,
      nextSortType: newSortType,
    };

    const data = [...tokens];
    if (propName === 'displaySuffix') {
      data.sort((a, b) => (sortOrder === 'asc'
        ? (a.displaySuffix || '').localeCompare(b.displaySuffix || '')
        : (b.displaySuffix || '').localeCompare(a.displaySuffix || '')));
    } else if (propName === 'status') {
      data.sort((a, b) => (sortOrder === 'asc'
        ? (a.status || '').localeCompare(b.status || '')
        : (b.status || '').localeCompare(a.status || '')));
    } else if (propName === 'createdAt') {
      data.sort((a, b) => {
        const dateA = a.createdAt ? new Date(a.createdAt).getTime() : 0;
        const dateB = b.createdAt ? new Date(b.createdAt).getTime() : 0;
        return sortOrder === 'asc' ? dateA - dateB : dateB - dateA;
      });
    }
    setTokens(data);
    setSortBy(newSortField);
  };

  const togglePermission = (permission) => {
    setPermissions((selected) => selected.includes(permission)
      ? selected.filter((item) => item !== permission)
      : [...selected, permission]);
    setValidationError('');
  };

  const closeCreateModal = () => {
    if (pending) {
      return;
    }
    setShowCreateModal(false);
    setPermissions([]);
    setComment('');
    setValidationError('');
    setSelectedCodeSpaceNames([]);
    setIsCodeSpaceMissing(false);
  };

  const createToken = () => {
    if (permissions.length === 0) {
      setValidationError('Select at least one permission.');
      return;
    }
    if (selectedCodeSpaceNames.length === 0) {
      setIsCodeSpaceMissing(true);
      return;
    }
    setPending(true);
    ProgressIndicator.show();
    CodeSpaceApiClient.createPersonalAccessToken({ permissions, comment, codeSpaces: selectedCodeSpaceNames })
      .then((response) => {
        const createdToken = response?.data?.token;
        if (!createdToken) {
          throw new Error('Unable to create PAT.');
        }
        setRevealedToken(createdToken);
        setShowCreateModal(false);
        setShowRevealModal(true);
        setPermissions([]);
        setComment('');
        setValidationError('');
        setSelectedCodeSpaceNames([]);
        setIsCodeSpaceMissing(false);
        setTokens((currentTokens) => [{
          version: response.data.version,
          displaySuffix: response.data.displaySuffix,
          status: 'ACTIVE',
          permissions: response.data.permissions,
          comment: response.data.comment,
          createdAt: response.data.createdAt,
          codeSpaceProjectCount: response.data.codeSpaceProjectCount,
          codeSpaces: response.data.codeSpaceProjectNames || selectedCodeSpaceNames,
        }, ...currentTokens]);
      })
      .catch((error) => {
        Notification.show(error?.response?.data?.errors?.[0]?.message || error?.message || 'Unable to create PAT.', 'alert');
      })
      .finally(() => {
        setPending(false);
        ProgressIndicator.hide();
      });
  };

  const closeRevealModal = () => {
    setShowRevealModal(false);
    setRevealedToken('');
  };

  const copyToken = async () => {
    try {
      await navigator.clipboard.writeText(revealedToken);
      Notification.show('Copied to clipboard.');
    } catch (error) {
      Notification.show('Unable to copy token.', 'alert');
    }
  };

  const revokeToken = () => {
    setPending(true);
    ProgressIndicator.show();
    CodeSpaceApiClient.revokePersonalAccessToken(revokeVersion)
      .then(() => {
        setShowRevokeModal(false);
        setRevokeVersion(null);
        setTokens((currentTokens) => currentTokens.map((token) => (
          token.version === revokeVersion ? { ...token, status: 'REVOKED' } : token
        )));
        Notification.show('PAT revoked.');
      })
      .catch((error) => {
        Notification.show(error?.response?.data?.errors?.[0]?.message || error?.message || 'Unable to revoke PAT.', 'alert');
      })
      .finally(() => {
        setPending(false);
        ProgressIndicator.hide();
      });
  };

  const deleteTokenVault = () => {
    setPending(true);
    ProgressIndicator.show();
    CodeSpaceApiClient.deletePersonalAccessTokenVault(deleteVersion)
      .then(() => {
        setShowDeleteModal(false);
        setTokens((currentTokens) => currentTokens.filter((token) => token.version !== deleteVersion));
        setDeleteVersion(null);
        Notification.show('PAT deleted.');
      })
      .catch((error) => {
        Notification.show(error?.response?.data?.errors?.[0]?.message || error?.message || 'Unable to delete PAT.', 'alert');
      })
      .finally(() => {
        setPending(false);
        ProgressIndicator.hide();
      });
  };

  const HowToUseModalContent = (
    <div className={Styles.modalHowToContentWrapper}>
      <div className="expansion-panel-group airflowexpansionPanel">
        <div className={classNames('expansion-panel')}>
          <span className="animation-wrapper"></span>
          <input type="checkbox" className="ff-only" id="pat-howto-1" defaultChecked />
          <label className={classNames('expansion-panel-label', Styles.howToHeader)} htmlFor="pat-howto-1">
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', width: '100%' }}>
              <span>1. What is a CodeSpace Personal Access Token (PAT)?</span>
              <i tooltip-data="Expand" className="icon down-up-flip" />
            </div>
          </label>
          <div className="expansion-panel-content">
            <div className={classNames(Styles.info)}>
              A CodeSpace PAT is a personal, long-lived token that lets external tools such as
              CI/CD pipelines, scripts or automation bots access your CodeSpaces through the DnA
              External CodeSpace API, without an interactive login.
              <ul>
                <li>A token is created by you and acts on your behalf.</li>
                <li>A token is limited to the CodeSpaces (projects) you select and the permissions you grant.</li>
                <li>
                  It only works for CodeSpaces where you are still the owner or a collaborator.
                  If you lose access to a CodeSpace, the token stops working for it.
                </li>
                <li>Tokens start with the prefix <code>cs_pat_v1_</code>.</li>
              </ul>
            </div>
          </div>
        </div>

        <div className={classNames('expansion-panel')}>
          <span className="animation-wrapper"></span>
          <input type="checkbox" className="ff-only" id="pat-howto-2" />
          <label className={classNames('expansion-panel-label', Styles.howToHeader)} htmlFor="pat-howto-2">
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', width: '100%' }}>
              <span>2. Permissions</span>
              <i tooltip-data="Expand" className="icon down-up-flip" />
            </div>
          </label>
          <div className="expansion-panel-content">
            <div className={classNames(Styles.info)}>
              Choose only the permissions your tool needs:
              <ul>
                <li><code>workspace:read</code> – read CodeSpace details (e.g. status, project info).</li>
                <li><code>workspace:deploy:staging</code> – trigger deployments to the Staging environment.</li>
                <li><code>workspace:deploy:production</code> – trigger deployments to the Production environment.</li>
                <li><code>workspace:build:manage</code> – manage build actions for the workspace.</li>
              </ul>
              A request is rejected (403) if the token lacks the required permission or the CodeSpace
              is not in the token&apos;s scope.
            </div>
          </div>
        </div>

        <div className={classNames('expansion-panel')}>
          <span className="animation-wrapper"></span>
          <input type="checkbox" className="ff-only" id="pat-howto-3" />
          <label className={classNames('expansion-panel-label', Styles.howToHeader)} htmlFor="pat-howto-3">
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', width: '100%' }}>
              <span>3. Create a token</span>
              <i tooltip-data="Expand" className="icon down-up-flip" />
            </div>
          </label>
          <div className="expansion-panel-content">
            <div className={classNames(Styles.info)}>
              <ol>
                <li>Click &quot;Create new PAT&quot;.</li>
                <li>Select the CodeSpace(s) the token should be allowed to access.</li>
                <li>Select the permission(s).</li>
                <li>
                  Optionally add a comment (max. 50 characters) to remember what the token is used for,
                  e.g. &quot;Jenkins pipeline&quot;.
                </li>
                <li>
                  Click Create. The full token is shown ONLY ONCE – copy it immediately and store it
                  in a secure place (e.g. your CI secret store / vault).
                </li>
              </ol>
              After closing the dialog, only the masked value (<code>cs_pat_…****xxxx</code>) is visible.
              <br /><br />
              <strong>Note:</strong> the CodeSpace selection is fixed at creation. If you need access to another
              CodeSpace later, create a new token.
            </div>
          </div>
        </div>

        <div className={classNames('expansion-panel')}>
          <span className="animation-wrapper"></span>
          <input type="checkbox" className="ff-only" id="pat-howto-4" />
          <label className={classNames('expansion-panel-label', Styles.howToHeader)} htmlFor="pat-howto-4">
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', width: '100%' }}>
              <span>4. Use the token</span>
              <i tooltip-data="Expand" className="icon down-up-flip" />
            </div>
          </label>
          <div className="expansion-panel-content">
            <div className={classNames(Styles.info)}>
              Send the token as a Bearer token in the <code>Authorization</code> header when calling the
              External CodeSpace API:
              <pre>Authorization: Bearer cs_pat_v1_xxxxxxxxxxxxxxxx</pre>
              Available operations:
              <ul>
                <li>Get CodeSpace details – requires <code>workspace:read</code>.</li>
                <li>Trigger a deployment (Staging or Production) – requires the matching deploy permission.</li>
                <li>Manage build actions – requires <code>workspace:build:manage</code>.</li>
              </ul>
              For the exact endpoints, request parameters, request/response examples and to try the API
              out, open the API documentation:
              <br />
              <a href={swaggerUrl} target="_blank" rel="noopener noreferrer">External CodeSpace API (Swagger)</a>
            </div>
          </div>
        </div>

        <div className={classNames('expansion-panel')}>
          <span className="animation-wrapper"></span>
          <input type="checkbox" className="ff-only" id="pat-howto-5" />
          <label className={classNames('expansion-panel-label', Styles.howToHeader)} htmlFor="pat-howto-5">
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', width: '100%' }}>
              <span>5. Limits and behaviour</span>
              <i tooltip-data="Expand" className="icon down-up-flip" />
            </div>
          </label>
          <div className="expansion-panel-content">
            <div className={classNames(Styles.info)}>
              <ul>
                <li>
                  Rate limit: each token can make a limited number of requests in a short time window
                  (by default 5 requests per 7 seconds). Requests above the limit are rejected (HTTP 429) –
                  add a short wait/retry in your scripts.
                </li>
                <li>Tokens do not expire automatically (&quot;Never expires&quot;). Revoke tokens you no longer need.</li>
                <li>After revocation, a token may take a few minutes to stop working everywhere.</li>
              </ul>
            </div>
          </div>
        </div>

        <div className={classNames('expansion-panel')}>
          <span className="animation-wrapper"></span>
          <input type="checkbox" className="ff-only" id="pat-howto-6" />
          <label className={classNames('expansion-panel-label', Styles.howToHeader)} htmlFor="pat-howto-6">
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', width: '100%' }}>
              <span>6. Revoke a token</span>
              <i tooltip-data="Expand" className="icon down-up-flip" />
            </div>
          </label>
          <div className="expansion-panel-content">
            <div className={classNames(Styles.info)}>
              Click the revoke action next to a token in the list and confirm. Any tool using that
              token will lose access. Revoke immediately if a token was shared or exposed by mistake,
              then create a new one.
            </div>
          </div>
        </div>

        <div className={classNames('expansion-panel')}>
          <span className="animation-wrapper"></span>
          <input type="checkbox" className="ff-only" id="pat-howto-7" />
          <label className={classNames('expansion-panel-label', Styles.howToHeader)} htmlFor="pat-howto-7">
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', width: '100%' }}>
              <span>7. Security best practices / Troubleshooting</span>
              <i tooltip-data="Expand" className="icon down-up-flip" />
            </div>
          </label>
          <div className="expansion-panel-content">
            <div className={classNames(Styles.info)}>
              <ul>
                <li>Treat a PAT like a password: never commit it to Git, never paste it in chats or tickets.</li>
                <li>Use one token per tool/pipeline and add a comment, so you can revoke it individually.</li>
                <li>Grant the minimum permissions; avoid production deploy permission unless required.</li>
                <li>401 Unauthorized: token missing, malformed, revoked or invalid – check the header and create a new token if needed.</li>
                <li>403 Forbidden: token lacks the required permission, the CodeSpace is not in its scope, or you are no longer owner/collaborator of that CodeSpace.</li>
                <li>429 Too Many Requests: rate limit hit – retry after a few seconds.</li>
              </ul>
              Need help? Reach us via the{' '}
              <a href={Envs.CODESPACE_TEAMS_LINK} target="_blank" rel="noopener noreferrer">Teams channel</a>
              {' '}or{' '}
              <a href={Envs.CODESPACE_MATTERMOST_LINK} target="_blank" rel="noopener noreferrer">Mattermost channel</a>.
            </div>
          </div>
        </div>
      </div>
    </div>
  );

  const createModalContent = (
    <div className={Styles.modalContent}>
      <header className={Styles.modalHeader}>
        <button className="modal-close-button" type="button" onClick={closeCreateModal} aria-label="Close">
          <i className="icon mbc-icon close thin" />
        </button>
      </header>
      <p><strong>Never expires.</strong> This token remains active until you revoke it.</p>
      <p>Keep this token secret. It will be shown only once.</p>
      <p>Select the codespaces this token can access.</p>
      <div className={Styles.codeSpaceSelector}>
        <Tags
          title={'Codespaces (max 25)'}
          max={25}
          chips={selectedCodeSpaceNames}
          placeholder={'Type to search codespaces...'}
          tags={codeSpaceNameOptions}
          setTags={(val) => { setSelectedCodeSpaceNames(val); setIsCodeSpaceMissing(false); }}
          isMandatory={true}
          showMissingEntryError={isCodeSpaceMissing}
          showAllTagsOnFocus={true}
          disableSelfTagAdd={true}
        />
      </div>
      <fieldset className={Styles.permissions}>
        <legend>Permissions</legend>
        {PAT_PERMISSIONS.map((permission) => (
          <label key={permission.value} className="checkbox">
            <span className="wrapper">
              <input
                type="checkbox"
                className="ff-only"
                checked={permissions.includes(permission.value)}
                onChange={() => togglePermission(permission.value)}
              />
            </span>
            <span className="label">{permission.label}</span>
          </label>
        ))}
      </fieldset>
      {validationError && <p className={Styles.validationError} role="alert">{validationError}</p>}
      <div className="input-field-group">
        <label className="input-label" htmlFor="pat-comment">Comment (optional), Max length : 50</label>
        <input
          type="text"
          id="pat-comment"
          className="input-field"
          value={comment}
          maxLength={50}
          onChange={(event) => setComment(event.target.value)}
        />
        <span style={{ fontSize: 'var(--font-size-smallest)', color: '#697582' }}>
          {comment.length}/50
        </span>
      </div>
      <div className={Styles.modalActions}>
        <button className="btn btn-primary" type="button" onClick={closeCreateModal} disabled={pending}>Cancel</button>
        <button className="btn btn-tertiary" type="button" onClick={createToken} disabled={pending}>
          Create PAT
        </button>
      </div>
    </div>
  );

  return (
    <div className={Styles.mainPanel}>
      <div className={Styles.wrapper}>
        <Caption title="Developers options" onBackClick={() => history.push('/')}>
          <div className={classNames(Styles.listHeader)}>
            <button
              className={'btn btn-primary'}
              tooltip-data="Refresh"
              onClick={loadTokens}
            >
              <i className="icon mbc-icon refresh" />
            </button>
            {tokens.length > 0 && (
              <>
                <button
                  className={classNames('btn btn-primary', Styles.configIcon)}
                  type="button"
                  onClick={() => setShowCreateModal(true)}
                >
                  <i className={'icon mbc-icon plus'} />
                  <span>&nbsp;Create new PAT</span>
                </button>
                <span className={Styles.headerSeparator}>|</span>
              </>
            )}
            <button
              className={classNames('btn btn-primary', Styles.configIcon)}
              type="button"
              tooltip-data="How to use CodeSpace PATs"
              onClick={() => setShowHowToModal(true)}
            >
              <i className={classNames('icon mbc-icon alert circle')} />
              <span>How to use?</span>
            </button>
          </div>
        </Caption>
        <div className={Styles.content}>
          {!loading && loadError && (
            <div className={Styles.emptyState}>
              <p>Unable to load personal access tokens.</p>
              <button className="btn btn-primary" type="button" onClick={loadTokens}>Try again</button>
            </div>
          )}
          {!loading && !loadError && tokens.length === 0 && (
            <div className={Styles.emptyState}>
              <h5>Create a new PAT token</h5>
              <button className="btn btn-tertiary" type="button" onClick={() => setShowCreateModal(true)}>
                Create new PAT
              </button>
            </div>
          )}
          {!loading && !loadError && tokens.length > 0 && (
            <div className={Styles.tableWrapper}>
              <table className={classNames('ul-table solutions', Styles.codeSpaceMargininone)}>
                <thead>
                  <tr className={classNames('header-row', Styles.tableTitle)}>
                    <th>
                      <label>Version</label>
                    </th>
                    <th onClick={() => sortByColumn('displaySuffix', sortBy.nextSortType)}>
                      <label
                        className={
                          'sortable-column-header ' +
                          (sortBy.name === 'displaySuffix' ? sortBy.currentSortType : '')
                        }
                      >
                        <i className="icon sort" />
                        Token
                      </label>
                    </th>
                    <th>
                      <label>Codespaces</label>
                    </th>
                    <th>
                      <label>Permissions</label>
                    </th>
                    <th onClick={() => sortByColumn('status', sortBy.nextSortType)}>
                      <label
                        className={
                          'sortable-column-header ' +
                          (sortBy.name === 'status' ? sortBy.currentSortType : '')
                        }
                      >
                        <i className="icon sort" />
                        Status
                      </label>
                    </th>
                    <th onClick={() => sortByColumn('createdAt', sortBy.nextSortType)}>
                      <label
                        className={
                          'sortable-column-header ' +
                          (sortBy.name === 'createdAt' ? sortBy.currentSortType : '')
                        }
                      >
                        <i className="icon sort" />
                        Created date
                      </label>
                    </th>
                    <th>
                      <label>Action</label>
                    </th>
                  </tr>
                </thead>
                <tbody>
                  {tokens.map((token) => (
                    <React.Fragment key={token.version}>
                      <tr className={classNames('data-row')}>
                        <td className={classNames('wrap-text')}>v{token.version}</td>
                        <td className={classNames('wrap-text')}>
                          <code>cs_pat_…****{token.displaySuffix}</code>
                          {token.comment && (
                            <div className={Styles.commentRow}>{`Comment: ${token.comment}`}</div>
                          )}
                        </td>
                        <td className={classNames('wrap-text')}>
                          <div className={Styles.rowTagColumn}>
                            {(token.codeSpaces || []).slice(0, 3).map((codeSpaceName, idx) => (
                              <div key={idx} className="chips read-only">
                                <label className="name">{codeSpaceName}</label>
                              </div>
                            ))}
                            {(token.codeSpaces || []).length > 3 && (
                              <span
                                className={Styles.moreTrigger}
                                onClick={(event) => {
                                  event.stopPropagation();
                                  setModalCodespaces(token.codeSpaces);
                                  setShowCodespaceModal(true);
                                }}
                              >
                                +{(token.codeSpaces || []).length - 3} more
                              </span>
                            )}
                          </div>
                        </td>
                        <td className={classNames('wrap-text')}>
                          <div className={Styles.permissionChips}>
                            {(token.permissions || []).map((permission) => (
                              <span className={Styles.permissionChip} key={permission}>
                                {PAT_PERMISSIONS.find((item) => item.value === permission)?.label || permission}
                              </span>
                            ))}
                          </div>
                        </td>
                        <td className={classNames('wrap-text')}>{token.status === 'REVOKED' ? 'Revoked' : 'Active'}</td>
                        <td className={classNames('wrap-text')}>{token.createdAt ? regionalDateAndTimeConversionSolution(token.createdAt) : '—'}</td>
                        <td className={classNames('wrap-text', Styles.actionCell)}>
                          {token.status === 'REVOKED' ? (
                            <button
                              className={Styles.actionBtn + ' btn btn-primary'}
                              type="button"
                              disabled={pending}
                              tooltip-data="Delete"
                              onClick={() => {
                                setDeleteVersion(token.version);
                                setShowDeleteModal(true);
                              }}
                            >
                              <i className={Styles.deleteIcon + ' icon mbc-icon trash-outline'} />
                            </button>
                          ) : (
                            <button
                              className={Styles.revokeBtn}
                              type="button"
                              disabled={pending}
                              onClick={() => {
                                setRevokeVersion(token.version);
                                setShowRevokeModal(true);
                              }}
                            >
                              Revoke
                            </button>
                          )}
                        </td>
                      </tr>
                    </React.Fragment>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      </div>
      {showCreateModal && (
        <Modal
          title="Create new PAT"
          show={showCreateModal}
          showAcceptButton={false}
          showCancelButton={false}
          hideCloseButton
          modalWidth="65%"
          content={createModalContent}
        />
      )}
      {showHowToModal && (
        <InfoModal
          title={'How to use CodeSpace Personal Access Tokens'}
          modalWidth={'60%'}
          modalStyle={{
            maxWidth: '70%',
          }}
          show={showHowToModal}
          content={HowToUseModalContent}
          onCancel={() => setShowHowToModal(false)}
        />
      )}
      {showRevealModal && (
        <Modal
          title="Personal access token"
          show={showRevealModal}
          showAcceptButton={false}
          showCancelButton={false}
          hideCloseButton
          content={(
            <div className={Styles.modalContent}>
              <header className={Styles.modalHeader}>
                <button className="modal-close-button" type="button" onClick={closeRevealModal} aria-label="Close">
                  <i className="icon mbc-icon close thin" />
                </button>
              </header>
              <p>Copy this token now. It will not be shown again.</p>
              <TextBox
                type="text"
                controlId="copyTokenInput"
                labelId="copyTokenLabel"
                label="Your Token"
                value={revealedToken}
                readOnly={true}
                placeholder=""
              />
              <div className={Styles.modalActions}>
                <button className="btn btn-primary" type="button" onClick={closeRevealModal}>Close</button>
                <button className="btn btn-tertiary" type="button" onClick={copyToken}>Copy</button>
              </div>
            </div>
          )}
        />
      )}
      {showRevokeModal && (
        <Modal
          title="Revoke PAT"
          show={showRevokeModal}
          showAcceptButton={false}
          showCancelButton={false}
          hideCloseButton
          content={(
            <div className={Styles.modalContent}>
              <header className={Styles.modalHeader}>
                <button className="modal-close-button" type="button" onClick={() => setShowRevokeModal(false)} aria-label="Close">
                  <i className="icon mbc-icon close thin" />
                </button>
              </header>
              <p>Are you sure you want to revoke this personal access token? This action cannot be undone.</p>
              <div className={Styles.modalActions}>
                <button className="btn btn-primary" type="button" disabled={pending} onClick={() => setShowRevokeModal(false)}>Cancel</button>
                <button className="btn btn-tertiary" type="button" disabled={pending} onClick={revokeToken}>Revoke</button>
              </div>
            </div>
          )}
        />
      )}
      {showCodespaceModal && (
        <Modal
          title="Codespaces"
          modalWidth="60%"
          showAcceptButton={false}
          showCancelButton={false}
          buttonAlignment="center"
          show={showCodespaceModal}
          scrollableContent={true}
          content={(
            <div className={Styles.tagColumn}>
              {modalCodespaces.map((name, idx) => (
                <div key={idx} className="chips read-only">
                  <label className="name">{name}</label>
                </div>
              ))}
            </div>
          )}
          onCancel={() => setShowCodespaceModal(false)}
        />
      )}
      {showDeleteModal && (
        <Modal
          title="Delete PAT"
          show={showDeleteModal}
          showAcceptButton={false}
          showCancelButton={false}
          hideCloseButton
          content={(
            <div className={Styles.modalContent}>
              <header className={Styles.modalHeader}>
                <button className="modal-close-button" type="button" onClick={() => setShowDeleteModal(false)} aria-label="Close">
                  <i className="icon mbc-icon close thin" />
                </button>
              </header>
              <p>Are you sure you want to delete this personal access token? This action cannot be undone.</p>
              <div className={Styles.modalActions}>
                <button className="btn btn-primary" type="button" disabled={pending} onClick={() => setShowDeleteModal(false)}>Cancel</button>
                <button className="btn btn-tertiary" type="button" disabled={pending} onClick={deleteTokenVault}>Delete</button>
              </div>
            </div>
          )}
        />
      )}
    </div>
  );
};

export default DeveloperOptions;

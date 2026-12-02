import classNames from 'classnames';
import React, { useEffect, useState } from 'react';
import { useHistory } from 'react-router-dom';

import Caption from 'dna-container/Caption';
import Modal from 'dna-container/Modal';
import Tags from 'dna-container/Tags';
import TextBox from 'dna-container/TextBox';
import { Notification, ProgressIndicator } from '../../common/modules/uilab/bundle/js/uilab.bundle';
import { CodeSpaceApiClient } from '../../apis/codespace.api';
import { regionalDateAndTimeConversionSolution } from '../../Utility/utils';
import Styles from './DeveloperOptions.scss';

const PAT_PERMISSIONS = [
  { value: 'workspace:read', label: 'Read' },
  { value: 'workspace:deploy:staging', label: 'Deploy staging' },
  { value: 'workspace:deploy:production', label: 'Deploy production' },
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
                <button
                  className={classNames('btn btn-primary', Styles.configIcon)}
                  type="button"
                  disabled
                >
                  <span>How to use?</span>
                </button>
              </>
            )}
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
                      <label>Version No.</label>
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
                      <tr className={classNames('data-row', token.comment && Styles.noBottomBorder)}>
                        <td className={classNames('wrap-text')}>v{token.version}</td>
                        <td className={classNames('wrap-text')}>
                          <code>cs_pat_…****{token.displaySuffix}</code>
                        </td>
                        <td className={classNames('wrap-text')}>
                          <div className={Styles.tagColumn}>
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
                      {token.comment && (
                        <tr className={classNames('data-row', Styles.commentTableRow)}>
                          <td />
                          <td className={Styles.commentRow} colSpan="2">{`Comment: ${token.comment}`}</td>
                          <td colSpan="4" />
                        </tr>
                      )}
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

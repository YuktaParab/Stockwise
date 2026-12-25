import { useEffect, useMemo, useState } from 'react';
import { useAuth } from '../auth/AuthContext.jsx';
import apiClient from '../api/client.js';
import Sidebar from '../components/Sidebar.jsx';
import UserMenu from '../components/UserMenu.jsx';
import '../styles/dashboard.css';
import '../styles/products.css';
import '../styles/day-five.css';
import '../styles/reports-settings.css';

const userRoles = ['ADMIN', 'MANAGER', 'STAFF'];

function SettingsPage() {
  const { user, logout, updateUser, preferences, updatePreferences } = useAuth();
  const canManageInventorySettings = user.role === 'ADMIN' || user.role === 'MANAGER';
  const isAdministrator = user.role === 'ADMIN';
  const [profile, setProfile] = useState(null);
  const [profileName, setProfileName] = useState('');
  const [preferencesForm, setPreferencesForm] = useState(preferences);
  const [inventorySettings, setInventorySettings] = useState(null);
  const [users, setUsers] = useState([]);
  const [userRolesDraft, setUserRolesDraft] = useState({});
  const [userSearch, setUserSearch] = useState('');
  const [passwordForm, setPasswordForm] = useState({
    currentPassword: '',
    newPassword: '',
    confirmNewPassword: '',
  });
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState('');
  const [feedback, setFeedback] = useState(null);
  const [saving, setSaving] = useState('');

  useEffect(() => {
    const controller = new AbortController();
    const requests = [
      apiClient.get('/api/settings/profile', { signal: controller.signal }),
      apiClient.get('/api/settings/preferences', { signal: controller.signal }),
    ];
    if (canManageInventorySettings) {
      requests.push(apiClient.get('/api/settings/inventory', { signal: controller.signal }));
    }
    if (isAdministrator) {
      requests.push(apiClient.get('/api/settings/users', { signal: controller.signal }));
    }

    setLoading(true);
    setLoadError('');
    Promise.all(requests)
      .then((responses) => {
        setProfile(responses[0].data);
        setProfileName(responses[0].data.fullName);
        setPreferencesForm(responses[1].data);
        updatePreferences(responses[1].data);
        let responseIndex = 2;
        if (canManageInventorySettings) {
          setInventorySettings(responses[responseIndex].data);
          responseIndex += 1;
        }
        if (isAdministrator) {
          setUsers(responses[responseIndex].data);
          setUserRolesDraft(Object.fromEntries(
            responses[responseIndex].data.map((account) => [account.id, account.role]),
          ));
        }
      })
      .catch((error) => {
        if (!controller.signal.aborted) {
          setLoadError(error.response?.data?.detail || 'Settings could not be loaded.');
        }
      })
      .finally(() => {
        if (!controller.signal.aborted) {
          setLoading(false);
        }
      });

    return () => controller.abort();
  }, [canManageInventorySettings, isAdministrator, updatePreferences]);

  const filteredUsers = useMemo(() => {
    const query = userSearch.trim().toLocaleLowerCase();
    return users.filter((account) =>
      !query
      || account.fullName.toLocaleLowerCase().includes(query)
      || account.email.toLocaleLowerCase().includes(query),
    );
  }, [users, userSearch]);

  async function saveProfile(event) {
    event.preventDefault();
    setSaving('profile');
    setFeedback(null);
    try {
      const { data } = await apiClient.put('/api/settings/profile', { fullName: profileName.trim() });
      setProfile(data);
      setProfileName(data.fullName);
      updateUser(data);
      setFeedback({ type: 'success', message: 'Profile name updated.' });
    } catch (error) {
      setFeedback({ type: 'error', message: error.response?.data?.detail || 'Profile could not be updated.' });
    } finally {
      setSaving('');
    }
  }

  async function changePassword(event) {
    event.preventDefault();
    setFeedback(null);
    if (passwordForm.newPassword !== passwordForm.confirmNewPassword) {
      setFeedback({ type: 'error', message: 'New password and confirmation do not match.' });
      return;
    }
    if (new TextEncoder().encode(passwordForm.newPassword).length > 72) {
      setFeedback({ type: 'error', message: 'New password must be 72 UTF-8 bytes or fewer.' });
      return;
    }

    setSaving('password');
    try {
      const { data } = await apiClient.post('/api/settings/password', passwordForm);
      setPasswordForm({ currentPassword: '', newPassword: '', confirmNewPassword: '' });
      setFeedback({ type: 'success', message: data.message });
      window.setTimeout(logout, 1400);
    } catch (error) {
      setFeedback({ type: 'error', message: error.response?.data?.detail || 'Password could not be changed.' });
    } finally {
      setSaving('');
    }
  }

  async function saveInventorySettings(event) {
    event.preventDefault();
    setSaving('inventory');
    setFeedback(null);
    try {
      const payload = {
        defaultLowStockThreshold: Number(inventorySettings.defaultLowStockThreshold),
        defaultReorderLeadTimeDays: Number(inventorySettings.defaultReorderLeadTimeDays),
        safetyStockDays: Number(inventorySettings.safetyStockDays),
        targetStockCoverageDays: Number(inventorySettings.targetStockCoverageDays),
      };
      const { data } = await apiClient.put('/api/settings/inventory', payload);
      setInventorySettings(data);
      setFeedback({ type: 'success', message: 'Inventory settings saved and will be used for new product defaults and reorder recommendations.' });
    } catch (error) {
      setFeedback({ type: 'error', message: error.response?.data?.detail || 'Inventory settings could not be saved.' });
    } finally {
      setSaving('');
    }
  }

  async function savePreferences(event) {
    event.preventDefault();
    setSaving('preferences');
    setFeedback(null);
    try {
      const payload = {
        dateDisplayFormat: preferencesForm.dateDisplayFormat,
        showHealthCards: preferencesForm.showHealthCards,
        showHealthDistribution: preferencesForm.showHealthDistribution,
      };
      const { data } = await apiClient.put('/api/settings/preferences', payload);
      setPreferencesForm(data);
      updatePreferences(data);
      setFeedback({ type: 'success', message: 'Application preferences saved.' });
    } catch (error) {
      setFeedback({ type: 'error', message: error.response?.data?.detail || 'Preferences could not be saved.' });
    } finally {
      setSaving('');
    }
  }

  async function saveUserRole(account) {
    const role = userRolesDraft[account.id];
    if (role === account.role) {
      return;
    }
    setSaving(`user-${account.id}`);
    setFeedback(null);
    try {
      const { data } = await apiClient.put(`/api/settings/users/${account.id}/role`, { role });
      setUsers((current) => current.map((item) => item.id === account.id ? data : item));
      setUserRolesDraft((current) => ({ ...current, [account.id]: data.role }));
      setFeedback({ type: 'success', message: `Role updated for ${data.fullName}.` });
    } catch (error) {
      setUserRolesDraft((current) => ({ ...current, [account.id]: account.role }));
      setFeedback({ type: 'error', message: error.response?.data?.detail || 'User role could not be changed.' });
    } finally {
      setSaving('');
    }
  }

  function updateInventoryField(event) {
    const { name, value } = event.target;
    setInventorySettings((current) => ({ ...current, [name]: value }));
  }

  function updatePreferenceField(event) {
    const { name, value, checked, type } = event.target;
    setPreferencesForm((current) => ({
      ...current,
      [name]: type === 'checkbox' ? checked : value,
    }));
  }

  return (
    <div className="app-shell">
      <Sidebar />
      <main className="main-content">
        <header className="topbar">
          <div className="breadcrumb"><span>Workspace</span><span className="breadcrumb-divider">/</span><strong>Settings</strong></div>
          <UserMenu />
        </header>
        <div className="settings-content">
          <section className="reports-heading">
            <div>
              <p className="product-eyebrow">WORKSPACE</p>
              <h1>Settings</h1>
              <p className="products-description">Manage your profile, security, and inventory preferences.</p>
            </div>
          </section>

          {feedback && <div className={`product-feedback product-feedback--${feedback.type}`} role={feedback.type === 'error' ? 'alert' : 'status'}>{feedback.message}</div>}
          {loadError && <div className="report-error" role="alert">{loadError}</div>}
          {loading ? (
            <div className="report-state" role="status"><span className="loading-spinner" /> Loading settings…</div>
          ) : !profile || !preferencesForm ? (
            <div className="report-state report-state--error">Settings are unavailable.</div>
          ) : (
            <div className="settings-sections">
              <section className="settings-section">
                <div className="report-section-heading"><div><h2>My profile</h2><p>Only your display name can be changed here.</p></div></div>
                <form className="settings-form" onSubmit={saveProfile}>
                  <label className="product-field"><span>Name</span><input value={profileName} onChange={(event) => setProfileName(event.target.value)} minLength={2} maxLength={100} required /></label>
                  <label className="product-field"><span>Email</span><input value={profile.email} readOnly /></label>
                  <label className="product-field"><span>Role</span><input value={profile.role} readOnly /></label>
                  <div className="settings-form-actions"><button className="product-primary-button" type="submit" disabled={saving === 'profile'}>{saving === 'profile' ? 'Saving…' : 'Save profile'}</button></div>
                </form>
              </section>

              <section className="settings-section">
                <div className="report-section-heading"><div><h2>Change password</h2><p>Passwords require at least 12 characters. Your current token will be revoked after a successful change.</p></div></div>
                <form className="settings-form" onSubmit={changePassword}>
                  <label className="product-field"><span>Current password</span><input type="password" value={passwordForm.currentPassword} onChange={(event) => setPasswordForm({ ...passwordForm, currentPassword: event.target.value })} autoComplete="current-password" required /></label>
                  <label className="product-field"><span>New password</span><input type="password" value={passwordForm.newPassword} onChange={(event) => setPasswordForm({ ...passwordForm, newPassword: event.target.value })} minLength={12} maxLength={72} autoComplete="new-password" required /></label>
                  <label className="product-field"><span>Confirm new password</span><input type="password" value={passwordForm.confirmNewPassword} onChange={(event) => setPasswordForm({ ...passwordForm, confirmNewPassword: event.target.value })} minLength={12} maxLength={72} autoComplete="new-password" required /></label>
                  <div className="settings-form-actions"><button className="product-primary-button" type="submit" disabled={saving === 'password'}>{saving === 'password' ? 'Updating…' : 'Change password'}</button></div>
                </form>
              </section>

              {canManageInventorySettings && inventorySettings && (
                <section className="settings-section">
                  <div className="report-section-heading"><div><h2>Inventory configuration</h2><p>The low-stock default applies only to newly created products. Existing product minimums remain unchanged.</p></div></div>
                  <form className="settings-form" onSubmit={saveInventorySettings}>
                    <label className="product-field"><span>Default low-stock threshold</span><input name="defaultLowStockThreshold" type="number" min="0" max="1000000" step="1" value={inventorySettings.defaultLowStockThreshold} onChange={updateInventoryField} required /></label>
                    <label className="product-field"><span>Default reorder lead time (days)</span><input name="defaultReorderLeadTimeDays" type="number" min="1" max="365" step="1" value={inventorySettings.defaultReorderLeadTimeDays} onChange={updateInventoryField} required /></label>
                    <label className="product-field"><span>Safety stock (days)</span><input name="safetyStockDays" type="number" min="0" max="365" step="1" value={inventorySettings.safetyStockDays} onChange={updateInventoryField} required /></label>
                    <label className="product-field"><span>Target stock coverage (days)</span><input name="targetStockCoverageDays" type="number" min="1" max="365" step="1" value={inventorySettings.targetStockCoverageDays} onChange={updateInventoryField} required /></label>
                    <p className="settings-help">Target coverage must be at least lead time plus safety-stock days.</p>
                    <div className="settings-form-actions"><button className="product-primary-button" type="submit" disabled={saving === 'inventory'}>{saving === 'inventory' ? 'Saving…' : 'Save inventory settings'}</button></div>
                  </form>
                </section>
              )}

              <section className="settings-section">
                <div className="report-section-heading"><div><h2>Application preferences</h2><p>Preferences are saved to your user profile and applied across the app.</p></div></div>
                <form className="settings-form" onSubmit={savePreferences}>
                  <label className="product-field"><span>Currency</span><input value="Indian Rupee (INR ₹)" readOnly /></label>
                  <label className="product-field"><span>Date display format</span><select name="dateDisplayFormat" value={preferencesForm.dateDisplayFormat} onChange={updatePreferenceField}><option value="DD_MM_YYYY">DD/MM/YYYY</option><option value="MM_DD_YYYY">MM/DD/YYYY</option><option value="YYYY_MM_DD">YYYY-MM-DD</option></select></label>
                  <label className="settings-checkbox"><input type="checkbox" name="showHealthCards" checked={preferencesForm.showHealthCards} onChange={updatePreferenceField} /><span>Show dashboard health cards</span></label>
                  <label className="settings-checkbox"><input type="checkbox" name="showHealthDistribution" checked={preferencesForm.showHealthDistribution} onChange={updatePreferenceField} /><span>Show dashboard health distribution</span></label>
                  <div className="settings-form-actions"><button className="product-primary-button" type="submit" disabled={saving === 'preferences'}>{saving === 'preferences' ? 'Saving…' : 'Save preferences'}</button></div>
                </form>
              </section>

              {isAdministrator && (
                <section className="settings-section">
                  <div className="report-section-heading"><div><h2>User management</h2><p>Change account roles. Self-demotion and removal of the last administrator are blocked.</p></div></div>
                  <label className="product-field settings-user-search"><span>Search users</span><input type="search" value={userSearch} onChange={(event) => setUserSearch(event.target.value)} placeholder="Name or email" /></label>
                  {filteredUsers.length ? (
                    <div className="report-table-wrap"><table className="products-table"><thead><tr><th>Name</th><th>Email</th><th>Role</th><th>Action</th></tr></thead><tbody>
                      {filteredUsers.map((account) => {
                        const isSelf = account.id === user.id;
                        const changed = userRolesDraft[account.id] !== account.role;
                        return <tr key={account.id}><td>{account.fullName}{isSelf ? ' (you)' : ''}</td><td>{account.email}</td><td><select aria-label={`Role for ${account.fullName}`} value={userRolesDraft[account.id] || account.role} disabled={isSelf || saving === `user-${account.id}`} onChange={(event) => setUserRolesDraft((current) => ({ ...current, [account.id]: event.target.value }))}>{userRoles.map((role) => <option value={role} key={role}>{role}</option>)}</select></td><td><button className="dayfive-text-button" type="button" disabled={!changed || saving === `user-${account.id}`} onClick={() => saveUserRole(account)}>{saving === `user-${account.id}` ? 'Saving…' : 'Save role'}</button></td></tr>;
                      })}
                    </tbody></table></div>
                  ) : <div className="report-empty">No users match the search.</div>}
                </section>
              )}
            </div>
          )}
        </div>
      </main>
    </div>
  );
}

export default SettingsPage;

import { useAuth } from '../auth/AuthContext.jsx';

function UserMenu() {
  const { user, logout } = useAuth();

  return (
    <div className="user-menu">
      <div className="user-identity">
        <span className="user-avatar" aria-hidden="true">
          {user.fullName.charAt(0).toUpperCase()}
        </span>
        <span className="user-details">
          <strong>{user.fullName}</strong>
          <span>{user.role}</span>
        </span>
      </div>
      <button className="logout-button" type="button" onClick={logout}>
        Log out
      </button>
    </div>
  );
}

export default UserMenu;

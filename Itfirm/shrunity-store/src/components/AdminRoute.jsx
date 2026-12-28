import { Link } from 'react-router-dom';
import ProtectedRoute from './ProtectedRoute';
import { EmptyState } from './StateViews';
import { useAuth } from '../context/AuthContext';

function AdminOnly({ children }) {
  const { user } = useAuth();
  if (user?.admin) return children;
  return (
    <div className="container-page py-10">
      <EmptyState title="Admins only">
        <p>Your account doesn't have access to this page.</p>
        <Link to="/" className="btn btn-primary">Back to the store</Link>
      </EmptyState>
    </div>
  );
}

// Hides admin pages from other users. The backend checks the role again on every change.
export default function AdminRoute({ children }) {
  return <ProtectedRoute><AdminOnly>{children}</AdminOnly></ProtectedRoute>;
}

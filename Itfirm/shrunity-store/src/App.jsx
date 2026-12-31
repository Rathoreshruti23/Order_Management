import { Route, Routes } from 'react-router-dom';
import Layout from './components/Layout';
import ProtectedRoute from './components/ProtectedRoute';
import AdminRoute from './components/AdminRoute';
import Home from './pages/Home';
import Products from './pages/Products';
import ProductDetails from './pages/ProductDetails';
import Cart from './pages/Cart';
import Checkout from './pages/Checkout';
import SignIn from './pages/SignIn';
import SignUp from './pages/SignUp';
import ConfirmEmail from './pages/ConfirmEmail';
import ResetPassword from './pages/ResetPassword';
import Profile from './pages/Profile';
import Orders from './pages/Orders';
import AdminDashboard from './pages/AdminDashboard';
import AdminOrders from './pages/AdminOrders';
import AdminProducts from './pages/AdminProducts';
import AdminProductForm from './pages/AdminProductForm';
import AdminCoupons from './pages/AdminCoupons';
import AdminNewsletter from './pages/AdminNewsletter';
import AdminReviews from './pages/AdminReviews';
import NewsletterLink from './pages/NewsletterLink';
import InfoPage from './pages/InfoPage';
import Wishlist from './pages/Wishlist';
import NotFound from './pages/NotFound';

export default function App() {
  return (
    <Routes>
      <Route element={<Layout />}>
        <Route index element={<Home />} />
        <Route path="products" element={<Products />} />
        <Route path="products/:id" element={<ProductDetails />} />
        <Route path="cart" element={<Cart />} />
        <Route path="wishlist" element={<Wishlist />} />
        <Route path="checkout" element={<ProtectedRoute><Checkout /></ProtectedRoute>} />
        <Route path="signin" element={<SignIn />} />
        <Route path="signup" element={<SignUp />} />
        <Route path="confirm-email" element={<ConfirmEmail />} />
        <Route path="reset-password" element={<ResetPassword />} />
        <Route path="profile" element={<ProtectedRoute><Profile /></ProtectedRoute>} />
        <Route path="orders" element={<ProtectedRoute><Orders /></ProtectedRoute>} />
        <Route path="admin/orders" element={<AdminRoute><AdminOrders /></AdminRoute>} />
        <Route path="admin/products" element={<AdminRoute><AdminProducts /></AdminRoute>} />
        <Route path="admin/products/new" element={<AdminRoute><AdminProductForm /></AdminRoute>} />
        <Route path="admin/products/:id" element={<AdminRoute><AdminProductForm /></AdminRoute>} />
        <Route path="admin/dashboard" element={<AdminRoute><AdminDashboard /></AdminRoute>} />
        <Route path="admin/coupons" element={<AdminRoute><AdminCoupons /></AdminRoute>} />
        <Route path="admin/newsletter" element={<AdminRoute><AdminNewsletter /></AdminRoute>} />
        <Route path="admin/reviews" element={<AdminRoute><AdminReviews /></AdminRoute>} />
        <Route path="newsletter/confirm" element={<NewsletterLink key="confirm" action="confirm" />} />
        <Route path="newsletter/unsubscribe" element={<NewsletterLink key="unsubscribe" action="unsubscribe" />} />
        <Route path="about" element={<InfoPage page="about" />} />
        <Route path="contact" element={<InfoPage page="contact" />} />
        <Route path="privacy" element={<InfoPage page="privacy" />} />
        <Route path="terms" element={<InfoPage page="terms" />} />
        <Route path="*" element={<NotFound />} />
      </Route>
    </Routes>
  );
}

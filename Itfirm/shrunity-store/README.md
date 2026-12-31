# Shrunity: Women's Fashion Store (React frontend)

React + Vite + Tailwind storefront with Google sign-in, a guest-friendly cart, and the **Luna AI Stylist** chat widget. It is ready to talk to a Spring Boot REST API.

## Run it

```bash
npm install
cp .env.example .env     # on Windows: copy .env.example .env
npm run dev              # http://localhost:5173
```

Start the Spring Boot backend first with the `dev` profile. It allows `http://localhost:5173` and loads demo products into an empty storefront.

With `VITE_USE_MOCK_DATA=true` the catalogue, the AI stylist and the newsletter form use built-in demo data, so the storefront works without a backend. **Sign in, sign up, checkout and orders always call the backend** and show a clear error if it is unreachable. Nothing fakes a successful login.

## Environment variables

| Variable | Purpose |
| --- | --- |
| `VITE_API_BASE_URL` | Spring Boot base URL, e.g. `http://localhost:8080/api` |
| `VITE_GOOGLE_CLIENT_ID` | Google OAuth *Web* client ID (public). Add `http://localhost:5173` under "Authorized JavaScript origins" in Google Cloud Console. Start the backend with the same ID in `GOOGLE_CLIENT_ID` |
| `VITE_USE_MOCK_DATA` | `true` = demo products / AI / newsletter, `false` (default) = call the API |

Never put API secrets or AI provider keys in `VITE_*` variables: they are bundled into the browser code.

## Structure

```
src/
  components/   Navbar, Footer, ProductCard, AiStylist, GoogleAuthButton, Field, ...
  pages/        Home, Products, ProductDetails, Cart, Checkout, SignIn, SignUp, Profile, Orders, InfoPage
  context/      AuthContext, CartContext, WishlistContext, ToastContext
  services/     api.js (Axios), authService, productService, cartService, orderService, aiService, newsletterService, mockStylist
  hooks/        useProducts / useProduct
  data/         demo products, categories, sample reviews
  utils/        formatting and form validators
```

## Routes

`/` `/products` `/products/:id` `/cart` `/signin` `/signup` are public. `/checkout`, `/profile` and `/orders` are protected. `/admin/products` and `/admin/orders` are for admins only: run `UPDATE users SET role = 'ROLE_ADMIN' WHERE email = '...';` in MySQL to make one. `/about`, `/contact`, `/privacy`, `/terms` are footer pages with placeholder copy.

## Auth and cart flow

- Add to Cart works for guests; the cart lives in `localStorage` (`shrunity.cart.v1`).
- **Buy Now** adds the item and goes to `/checkout`. **Proceed to Checkout** goes to `/checkout`. If the user is signed out, `ProtectedRoute` redirects to `/signin` and remembers the target; after sign-in or sign-up (email or Google) they return to it, with the cart intact.
- On sign-in the saved cart is loaded and merged with anything added as a guest. Changes are then saved as a debounced snapshot (`PUT /cart`), and signing out empties the cart on that device. Failures are ignored.
- With `VITE_USE_MOCK_DATA=true`, checkout can't complete: demo products don't exist in the backend.

## Backend contract (change paths in `src/services/*`)

The backend currently provides `/auth/login`, `/auth/register`, `/auth/me`, `/auth/forgot-password`, `/auth/reset-password`, `/auth/confirm-email`, `/auth/resend-confirmation`, `/products`, `/products/{id}`, `/cart`, `/wishlist`, `/coupons`, `/orders`, `/newsletter`, `/ai/recommendations`, the reviews and the admin calls.

| Call | Request | Response |
| --- | --- | --- |
| `POST /auth/login` | `{ email, password }` | `{ token, user }` |
| `POST /auth/register` | `{ fullName, email, password }` | `{ token, user }` (omit `token` if email verification is required) |
| `POST /auth/google` | `{ idToken }` (Google ID token) | `{ token, user, passwordRemoved }`. Creates the account if there is none. `passwordRemoved` means an earlier password stopped working, because its email address was never confirmed |
| `GET /auth/me` | Bearer token | `{ id, fullName, email, admin, confirmEmail, avatarUrl? }`. `confirmEmail` is true while the customer should confirm their address |
| `POST /auth/confirm-email` | `{ token }` | 204; the emailed link is `/confirm-email#token=...` |
| `POST /auth/resend-confirmation` | Bearer token | 202; 400 within a minute of the last link |
| `POST /auth/forgot-password` | `{ email }` | 202 for any address; 503 if the backend has no mail server |
| `POST /auth/reset-password` | `{ token, password }` | 204; the emailed link is `/reset-password#token=...` |
| `GET /products` | `category, q, sort, maxPrice, trending, isNew, limit` | `Product[]` or Spring `Page` |
| `GET /products/{id}` | | `Product` |
| `POST /products`, `PUT /products/{id}` (admin) | `Product` without `id`, `rating` and `reviewCount` | `Product` |
| `DELETE /products/{id}` (admin) | | 2xx |
| `GET /products/{id}/reviews` | `page, size` | `{ content: Review[], page, totalPages, totalElements }` |
| `GET /reviews/latest` | | `Review[]`, the latest 3 with text |
| `GET` / `PUT` / `DELETE /products/{id}/reviews/mine` | Bearer token; to save: `{ rating, text? }` | `{ allowed, review, rating, reviewCount }`. `allowed`: whether this customer had the product delivered. The last two are the product's |
| `GET /admin/reviews` (admin) | `hidden, page, size` | the first, with `customerEmail` |
| `PUT /admin/products/{id}/reviews/{reviewId}` (admin) | `{ hidden }` | `Review`. A hidden one doesn't count towards the rating |
| `POST /admin/images` (admin) | multipart form, the photo as `file` | `{ image }`, to save as the product's `image` |
| `GET /images/{id}` | | the photo |
| `GET` / `PUT /cart` | `{ items: [{ productId, size, color, quantity }] }` | the same items plus `name, image, price, mrp, available` |
| `GET /wishlist` | Bearer token | `[productId]`, oldest first |
| `POST /wishlist` | `{ productIds }` to add | the whole wishlist |
| `DELETE /wishlist/{productId}` | Bearer token | 204 |
| `POST /coupons/check` | `{ code, items }` | `{ code, discount }`, or 400 with the reason |
| `GET` / `POST /admin/coupons` (admin) | `{ code, percent or amount, maxDiscount?, minOrder?, lastDay?, maxUses? }` | the coupons, or the new one |
| `PUT` / `DELETE /admin/coupons/{id}` (admin) | `{ active }` | 204. Only an unused one can be deleted |
| `POST /orders` | `{ items, shippingAddress, paymentMethod, couponCode? }`, method `COD` or `ONLINE` | `Order`. An `ONLINE` one is `Awaiting payment` and is cancelled if not paid within 30 minutes |
| `GET /orders/payment-methods` | | `["COD", "ONLINE"]`, or only `COD` if the backend has no Razorpay keys |
| `POST /orders/{id}/pay` | | `{ order, checkout }` to open Razorpay's window; `checkout` is null if nothing is left to pay |
| `POST /orders/{id}/check-payment` | | `Order`, after asking Razorpay whether it's paid |
| `GET /orders` | | `Order[]` or `Page` |
| `POST /orders/{id}/cancel` | | `Order`, until it ships |
| `POST /orders/{id}/return` | `{ items: [{ line, quantity }], reason, details?, upiId? }` | `Order`. Within 7 days of delivery, once per order. `upiId` is needed if it was paid in cash |
| `PUT /orders/{id}/return/upi` | `{ upiId }` | `Order`. Until the refund of an order paid in cash is sent |
| `GET /admin/dashboard` (admin) | `days`, today included | `{ sales, orders, previousSales, previousOrders, refunds, days: [{ date, sales, orders }], bestSellers, toShip, returnsToHandle, lowStockProducts, lowStock }` |
| `GET /admin/orders/returns` (admin) | `page, size` | like `/admin/orders`, for returns that need something done |
| `PUT /admin/orders/{id}/return` (admin) | `{ status, note, restock, upiId }` | the updated order. `status` is one of `orderReturn.nextStatuses`; declining needs a `note`, and `Refunded` needs the `upiId` the money was sent to if it was paid in cash |
| `GET /admin/orders` (admin) | `status, page, size` | `{ content, page, totalPages, totalElements }` |
| `PUT /admin/orders/{id}/status` (admin) | `{ status }` | the updated order |
| `POST /ai/recommendations` | `{ message, preferences, history }` | `{ reply, products, preferences }`, or 503 when the AI is off, busy or over its limit |
| `POST /newsletter/subscribe` | `{ email }` | 202, whether or not the address is on the list; the emailed link is `/newsletter/confirm#token=...` |
| `POST /newsletter/confirm` | `{ token }` | 204 |
| `POST /newsletter/unsubscribe` | `{ token }` | 204, or 400 if the link matches nobody; the link in each newsletter is `/newsletter/unsubscribe#token=...` |
| `GET /admin/newsletters` (admin) | | `{ subscribers, available, newsletters: [{ id, subject, text, createdAt, finishedAt, sent, failed }] }`, the latest 20 |
| `POST /admin/newsletters` (admin) | `{ subject, text }` | 202 and the newsletter, which is then sent in the background |
| `POST /admin/newsletters/test` (admin) | `{ subject, text }` | 202; emails it to the signed-in admin only |

`Product`: `{ id, name, category, price, salePrice, rating, reviewCount, sizes[], colors[{name,hex}], image, description, tags[], trending, isNew, stock }`. `stock` is `[{ size, color, quantity }]`, or `null` when it isn't tracked and the product never sells out.

Backend notes:
- Verify the Google ID token server-side (`GoogleTokenVerifier` does) and then issue your own JWT.
- Price orders from your own catalogue. The frontend never sends prices.
- Enable CORS for `http://localhost:5173` (and `http.cors(Customizer.withDefaults())` if Spring Security is on).
- The JWT is kept in browser storage ("Remember me" = localStorage, otherwise sessionStorage). For production, consider an httpOnly SameSite cookie instead.
- The AI provider key stays on the server; the frontend only calls `/ai/recommendations`. If that call fails (network or 5xx), the widget falls back to the clearly labelled demo stylist. To turn the AI on, start the backend with `AI_API_KEY`, a free Gemini key from https://aistudio.google.com. Free limits and data use are Google's: chats may be used to improve its products. For another service with the same API (Ollama, or Groq with a model that supports structured outputs), also set `AI_API_URL` and `AI_MODEL`. `AI_VISITOR_LIMIT` (20 an hour) and `AI_DAILY_LIMIT` (200) cap the messages; visitors who aren't signed in are told apart by IP address, so behind a proxy also set `SERVER_FORWARD_HEADERS_STRATEGY=native`.

### Luna with Ollama (free, no key)

[Ollama](https://ollama.com) runs an AI model on the computer the backend runs on. Install it, run `ollama pull llama3.2` (2 GB), and start the backend with:

| Variable | Value |
|---|---|
| `AI_API_KEY` | `ollama` (any word) |
| `AI_API_URL` | `http://localhost:11434/v1` |
| `AI_MODEL` | `llama3.2` |
| `AI_REASONING_EFFORT` | empty |
| `AI_TIMEOUT_SECONDS` | `90` |

Answers take several seconds, the first one longest. With many more products than the demo ones, also start Ollama with `OLLAMA_CONTEXT_LENGTH=16384`, or it cuts off part of the list. Small models are less precise than Gemini; try a larger one if the computer can run it.

## Images

A product's `image` is a web address, or `/images/{id}` for a photo uploaded by an admin, which is relative to `VITE_API_BASE_URL`.

Demo product images are Unsplash URLs in `src/data/products.js` and `src/data/categories.js`. If one fails to load, the UI shows a placeholder. Check each image matches its product and swap URLs freely. Replace the sample reviews in `src/data/reviews.js` and the placeholder privacy/terms text before launch.

## Build

```bash
npm run build && npm run preview
```

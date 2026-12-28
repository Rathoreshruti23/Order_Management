import { createContext, useCallback, useContext, useEffect, useMemo, useReducer, useRef, useState } from 'react';
import { FREE_SHIPPING_THRESHOLD, SHIPPING_FEE, USE_MOCK_DATA } from '../config';
import { cartService, lineKey, toPayload } from '../services/cartService';
import { useAuth } from './AuthContext';
import { useToast } from './ToastContext';

const STORAGE_KEY = 'shrunity.cart.v1';
// Whose saved cart the local one is a copy of, and whether it has changes that aren't saved yet:
// { userId, unsaved }. Missing for a guest cart.
const SYNC_KEY = 'shrunity.cart.sync';
const MAX_QTY = 10;
const CartContext = createContext(null);

function load() {
  try {
    const parsed = JSON.parse(localStorage.getItem(STORAGE_KEY) || '[]');
    if (!Array.isArray(parsed)) return [];
    // Demo products (IDs like "d1") left over from demo mode don't exist in the backend.
    return USE_MOCK_DATA ? parsed : parsed.filter((l) => Number.isInteger(l.productId));
  } catch {
    return [];
  }
}

const sync = {
  get() {
    try {
      return JSON.parse(localStorage.getItem(SYNC_KEY)) || {};
    } catch {
      return {};
    }
  },
  set(value) {
    try {
      if (value) localStorage.setItem(SYNC_KEY, JSON.stringify(value));
      else localStorage.removeItem(SYNC_KEY);
    } catch {
      /* storage unavailable */
    }
  },
};

// Everything from both carts. Where they share a line, the local quantity wins.
function mergeCarts(saved, local) {
  const localByKey = new Map(local.map((l) => [l.key, l]));
  const savedKeys = new Set(saved.map((l) => l.key));
  return [
    ...saved.map((l) => (localByKey.has(l.key) ? { ...l, qty: localByKey.get(l.key).qty } : l)),
    ...local.filter((l) => !savedKeys.has(l.key)),
  ];
}

function reducer(state, action) {
  switch (action.type) {
    case 'add': {
      const exists = state.some((l) => l.key === action.line.key);
      if (exists) {
        return state.map((l) => (l.key === action.line.key ? { ...l, qty: Math.min(MAX_QTY, l.qty + action.line.qty) } : l));
      }
      return [...state, action.line];
    }
    case 'remove':
      return state.filter((l) => l.key !== action.key);
    case 'qty':
      return state.map((l) => (l.key === action.key ? { ...l, qty: Math.max(1, Math.min(MAX_QTY, action.qty)) } : l));
    case 'restore':
      return action.merge ? mergeCarts(action.saved, state) : action.saved;
    case 'clear':
      return [];
    default:
      return state;
  }
}

export function CartProvider({ children }) {
  const [items, dispatch] = useReducer(reducer, undefined, load);
  const { user, isAuthenticated } = useAuth();
  const userId = isAuthenticated && !USE_MOCK_DATA ? user?.id ?? null : null;
  // Whose saved cart has been fetched, and how that went: 'ready' | 'failed'.
  const [restored, setRestored] = useState({ userId: null, status: null });
  const previousUserId = useRef(null);
  const lastSaved = useRef(null);
  const { push } = useToast();

  // Persist to localStorage so the guest cart survives reloads and the sign-in redirect.
  useEffect(() => {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(items));
    } catch {
      /* storage full or blocked */
    }
  }, [items]);

  // Signing in: fetch the saved cart. Anything added as a guest is merged into it.
  // Signing out: empty the local cart if it is safely saved, so the next person on this device doesn't get it.
  useEffect(() => {
    const previous = previousUserId.current;
    previousUserId.current = userId;
    if (userId == null) {
      setRestored({ userId: null, status: null });
      const { userId: owner, unsaved } = sync.get();
      if (previous != null && owner === previous && !unsaved) {
        sync.set(null);
        dispatch({ type: 'clear' });
      }
      return undefined;
    }
    let cancelled = false;
    cartService
      .get()
      .then((saved) => {
        if (cancelled) return;
        lastSaved.current = JSON.stringify(toPayload(saved));
        const { userId: owner, unsaved } = sync.get();
        // Unsaved changes to this user's own cart win, or items they just removed would come back.
        // Only a guest cart is merged: one left behind by another user is replaced.
        if (owner !== userId || !unsaved) dispatch({ type: 'restore', saved, merge: owner == null });
        setRestored({ userId, status: 'ready' });
      })
      .catch((err) => {
        if (cancelled) return;
        // Keep using the local cart, and don't overwrite a saved cart we couldn't read.
        console.debug('Saved cart not loaded:', err.message);
        setRestored({ userId, status: 'failed' });
      });
    return () => { cancelled = true; };
  }, [userId]);

  // Signed in with the saved cart loaded: save every change (debounced). Failures are non-fatal.
  const canSave = userId != null && restored.userId === userId && restored.status === 'ready';
  useEffect(() => {
    if (!canSave) return undefined;
    const payload = JSON.stringify(toPayload(items));
    if (payload === lastSaved.current) {
      sync.set({ userId });
      return undefined;
    }
    sync.set({ userId, unsaved: true });
    let cancelled = false;
    const timer = setTimeout(() => {
      cartService
        .save(items)
        .then(() => {
          lastSaved.current = payload;
          if (!cancelled) sync.set({ userId });
        })
        .catch((err) => console.debug('Cart sync skipped:', err.message));
    }, 800);
    return () => {
      cancelled = true;
      clearTimeout(timer);
    };
  }, [items, canSave, userId]);

  // Every change made by the shopper goes through here.
  const change = useCallback((action) => {
    const { userId: owner } = sync.get();
    if (owner != null) sync.set({ userId: owner, unsaved: true });
    dispatch(action);
  }, []);

  const addItem = useCallback(
    (product, { size, color, qty = 1, silent = false }) => {
      change({
        type: 'add',
        line: {
          key: lineKey(product.id, size, color),
          productId: product.id,
          name: product.name,
          image: product.image,
          price: product.salePrice ?? product.price,
          mrp: product.price,
          size,
          color,
          qty,
        },
      });
      if (!silent) push(`${product.name} added to your cart.`);
    },
    [push, change],
  );

  const removeItem = useCallback((key) => change({ type: 'remove', key }), [change]);
  const updateQty = useCallback((key, qty) => change({ type: 'qty', key, qty }), [change]);
  const clear = useCallback(() => change({ type: 'clear' }), [change]);

  const totals = useMemo(() => {
    const count = items.reduce((n, l) => n + l.qty, 0);
    const subtotal = items.reduce((n, l) => n + l.price * l.qty, 0);
    const mrpTotal = items.reduce((n, l) => n + l.mrp * l.qty, 0);
    const shipping = items.length === 0 || subtotal >= FREE_SHIPPING_THRESHOLD ? 0 : SHIPPING_FEE;
    return { count, subtotal, savings: mrpTotal - subtotal, shipping, total: subtotal + shipping };
  }, [items]);

  const restoring = userId != null && restored.userId !== userId;
  const value = useMemo(
    () => ({ items, restoring, ...totals, addItem, removeItem, updateQty, clear, maxQty: MAX_QTY }),
    [items, restoring, totals, addItem, removeItem, updateQty, clear],
  );

  return <CartContext.Provider value={value}>{children}</CartContext.Provider>;
}

export const useCart = () => useContext(CartContext);

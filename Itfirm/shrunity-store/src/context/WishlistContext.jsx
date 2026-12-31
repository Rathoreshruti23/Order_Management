import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';
import { USE_MOCK_DATA } from '../config';
import { getErrorMessage } from '../services/api';
import { wishlistService } from '../services/wishlistService';
import { useAuth } from './AuthContext';
import { useToast } from './ToastContext';

const KEY = 'shrunity.wishlist.v1';
// The ID of the user whose saved wishlist the local one is a copy of. Missing for a guest's.
const OWNER_KEY = 'shrunity.wishlist.owner';
const WishlistContext = createContext(null);

function load() {
  try {
    const parsed = JSON.parse(localStorage.getItem(KEY) || '[]');
    if (!Array.isArray(parsed)) return [];
    // Demo products (IDs like "d1") left over from demo mode don't exist in the backend.
    return USE_MOCK_DATA ? parsed : parsed.filter(Number.isInteger);
  } catch {
    return [];
  }
}

const owner = {
  get() {
    try {
      return JSON.parse(localStorage.getItem(OWNER_KEY));
    } catch {
      return null;
    }
  },
  set(userId) {
    try {
      if (userId == null) localStorage.removeItem(OWNER_KEY);
      else localStorage.setItem(OWNER_KEY, JSON.stringify(userId));
    } catch {
      /* storage unavailable */
    }
  },
};

const withChange = (list, id, wanted) => (wanted ? (list.includes(id) ? list : [...list, id]) : list.filter((x) => x !== id));

export function WishlistProvider({ children }) {
  const { user, status } = useAuth();
  const { push } = useToast();
  const userId = status === 'authenticated' && !USE_MOCK_DATA ? user?.id ?? null : null;
  const [ids, setIds] = useState(load);
  const [loadedFor, setLoadedFor] = useState(null); // whose saved wishlist was fetched, or failed to be
  const currentUserId = useRef(null);
  const queue = useRef(Promise.resolve()); // one request at a time, in the order of the taps
  const pending = useRef(new Map()); // product ID -> whether it should be saved, until the server knows

  useEffect(() => {
    try {
      localStorage.setItem(KEY, JSON.stringify(ids));
    } catch {
      /* ignore */
    }
  }, [ids]);

  useEffect(() => {
    currentUserId.current = userId;
    setLoadedFor(null);
    pending.current = new Map();
    const localOwner = owner.get();
    if (localOwner != null && localOwner !== userId && status !== 'loading') {
      // Signed out, or someone else signed in: they shouldn't see it. It is saved in the account.
      owner.set(null);
      setIds([]);
    }
    if (userId == null) return undefined;
    let cancelled = false;
    const guestIds = localOwner == null ? load() : [];
    queue.current = queue.current
      .then(() => (cancelled ? null : guestIds.length ? wishlistService.add(guestIds) : wishlistService.get()))
      .then((saved) => {
        if (cancelled) return;
        owner.set(userId);
        setIds([...pending.current].reduce((list, [id, wanted]) => withChange(list, id, wanted), saved));
      })
      .catch((err) => console.debug('Saved wishlist not loaded:', err.message)) // keep using the local one
      .finally(() => !cancelled && setLoadedFor(userId));
    return () => { cancelled = true; };
  }, [userId, status]);

  const toggle = useCallback((id) => {
    const wanted = !ids.includes(id);
    setIds((list) => withChange(list, id, wanted));
    if (userId == null) return;
    pending.current.set(id, wanted);
    queue.current = queue.current.then(async () => {
      if (currentUserId.current !== userId) return; // signed out meanwhile
      let failure = null;
      try {
        await (wanted ? wishlistService.add([id]) : wishlistService.remove(id));
      } catch (err) {
        failure = err;
      }
      if (currentUserId.current !== userId || pending.current.get(id) !== wanted) return; // tapped again
      pending.current.delete(id);
      if (failure) {
        setIds((list) => withChange(list, id, !wanted));
        push(getErrorMessage(failure, "We couldn't update your wishlist. Please try again."), 'error');
      }
    });
  }, [ids, userId, push]);

  const has = useCallback((id) => ids.includes(id), [ids]);
  const restoring = status === 'loading' || (userId != null && loadedFor !== userId);
  const value = useMemo(() => ({ ids, restoring, toggle, has }), [ids, restoring, toggle, has]);

  return <WishlistContext.Provider value={value}>{children}</WishlistContext.Provider>;
}

export const useWishlist = () => useContext(WishlistContext);

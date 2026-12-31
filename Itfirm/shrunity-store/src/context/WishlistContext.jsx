import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';
import { USE_MOCK_DATA } from '../config';
import { getErrorMessage, UNAUTHORIZED_EVENT } from '../services/api';
import { wishlistService } from '../services/wishlistService';
import { useAuth } from './AuthContext';
import { useToast } from './ToastContext';

// Only a guest's wishlist is stored in the browser. A customer's is kept in memory while they are signed in, so the
// next person on this device never gets it.
const KEY = 'shrunity.wishlist.v1';
const WishlistContext = createContext(null);

const withChange = (list, id, wanted) => (wanted ? (list.includes(id) ? list : [...list, id]) : list.filter((x) => x !== id));
// changes: product ID -> { wanted }
const withChanges = (list, changes) => [...changes].reduce((result, [id, { wanted }]) => withChange(result, id, wanted), list);

function readGuest(fallback = []) {
  try {
    const parsed = JSON.parse(localStorage.getItem(KEY) || '[]');
    if (!Array.isArray(parsed)) return [];
    // Demo products (IDs like "d1") left over from demo mode don't exist in the backend.
    return USE_MOCK_DATA ? parsed : parsed.filter(Number.isInteger);
  } catch {
    return fallback;
  }
}

export function WishlistProvider({ children }) {
  const { user, status } = useAuth();
  const { push } = useToast();
  const userId = status === 'authenticated' && !USE_MOCK_DATA ? user?.id ?? null : null;
  const [guest, setGuest] = useState(readGuest);
  const [saved, setSaved] = useState(null); // { userId, ids }: what the server has
  const [settledFor, setSettledFor] = useState(null); // whose saved wishlist was fetched, or failed to be
  const [pending, setPending] = useState(() => new Map()); // changes the server hasn't confirmed yet
  const guestRef = useRef(guest);
  const pendingRef = useRef(pending);
  const session = useRef(null); // { userId, ids } while signed in; ids is null until fetched
  const wasLoading = useRef(false);
  const queue = useRef(Promise.resolve()); // one request at a time, in the order of the taps

  // Starts from what is stored, because another tab may have changed it.
  const updateGuest = useCallback((change) => {
    guestRef.current = change(readGuest(guestRef.current));
    setGuest(guestRef.current);
    try {
      localStorage.setItem(KEY, JSON.stringify(guestRef.current));
    } catch {
      /* storage full or blocked */
    }
  }, []);

  const updatePending = useCallback((changes) => {
    pendingRef.current = changes;
    setPending(changes);
  }, []);

  const enqueue = useCallback((task) => {
    queue.current = queue.current.then(task).catch((err) => console.debug('Wishlist:', err.message));
  }, []);

  const confirm = useCallback((current, ids) => {
    current.ids = ids;
    if (session.current === current) setSaved({ userId: current.userId, ids });
  }, []);

  // Fetches the saved wishlist, and adds what this customer saved as a guest.
  const ensureLoaded = useCallback(async (current) => {
    if (current.ids) return;
    const guestIds = readGuest(guestRef.current);
    const ids = guestIds.length ? await wishlistService.add(guestIds) : await wishlistService.get();
    if (guestIds.length) updateGuest((list) => list.filter((id) => !guestIds.includes(id)));
    confirm(current, ids);
  }, [confirm, updateGuest]);

  const fetchSaved = useCallback((current) => enqueue(async () => {
    if (session.current !== current) return;
    try {
      await ensureLoaded(current); // tried again with the next change if it fails
    } finally {
      if (session.current === current) setSettledFor(current.userId);
    }
  }), [enqueue, ensureLoaded]);

  const send = useCallback((current, id, change) => {
    const isLatest = () => session.current === current && pendingRef.current.get(id) === change;
    enqueue(async () => {
      if (!isLatest()) return; // tapped again, or signed out
      let failure = null;
      try {
        await ensureLoaded(current);
        if (!isLatest()) return; // the next person may have signed in by now
        if (change.wanted) {
          confirm(current, await wishlistService.add([id]));
        } else {
          await wishlistService.remove(id);
          confirm(current, withChange(current.ids, id, false));
        }
      } catch (err) {
        failure = err;
      }
      if (!isLatest()) return;
      const rest = new Map(pendingRef.current);
      rest.delete(id);
      updatePending(rest); // the heart shows what the server has again
      if (failure) push(getErrorMessage(failure, "We couldn't update your wishlist. Please try again."), 'error');
    });
  }, [confirm, enqueue, ensureLoaded, push, updatePending]);

  useEffect(() => {
    if (status === 'loading') {
      wasLoading.current = true;
      return;
    }
    const tappedWhileLoading = wasLoading.current ? pendingRef.current : new Map();
    wasLoading.current = false;
    setSaved(null);
    setSettledFor(null);
    if (userId == null) {
      session.current = null;
      if (tappedWhileLoading.size) updateGuest((list) => withChanges(list, tappedWhileLoading));
      updatePending(new Map());
      return;
    }
    const current = { userId, ids: null };
    session.current = current;
    updatePending(tappedWhileLoading);
    fetchSaved(current);
    tappedWhileLoading.forEach((change, id) => send(current, id, change));
  }, [userId, status, fetchSaved, send, updateGuest, updatePending]);

  // The sign-in expired: keep what wasn't saved yet as a guest's, so that signing in again saves it.
  useEffect(() => {
    const onUnauthorized = () => {
      const changes = pendingRef.current;
      session.current = null;
      if (!changes.size) return;
      const added = [...changes.values()].some((c) => c.wanted);
      updateGuest((list) => withChanges(list, changes));
      updatePending(new Map());
      push(added ? 'Your sign-in has expired. Sign in again to save this to your account.'
        : 'Your sign-in has expired. Sign in again to change your wishlist.', 'error');
    };
    window.addEventListener(UNAUTHORIZED_EVENT, onUnauthorized);
    return () => window.removeEventListener(UNAUTHORIZED_EVENT, onUnauthorized);
  }, [push, updateGuest, updatePending]);

  const ids = useMemo(
    () => withChanges(userId != null && saved?.userId === userId ? saved.ids : guest, pending),
    [userId, saved, guest, pending],
  );

  const toggle = useCallback((id) => {
    const change = { wanted: !ids.includes(id) };
    if (userId == null && status !== 'loading') {
      updateGuest((list) => withChange(list, id, change.wanted));
      return;
    }
    updatePending(new Map(pendingRef.current).set(id, change));
    if (session.current) send(session.current, id, change); // else once we know who this is
  }, [ids, userId, status, send, updateGuest, updatePending]);

  const has = useCallback((id) => ids.includes(id), [ids]);
  const restoring = status === 'loading' || (userId != null && settledFor !== userId);
  const failed = userId != null && !restoring && saved?.userId !== userId;
  const retry = useCallback(() => {
    setSettledFor(null);
    if (session.current) fetchSaved(session.current);
  }, [fetchSaved]);
  const value = useMemo(() => ({ ids, restoring, failed, retry, toggle, has }), [ids, restoring, failed, retry, toggle, has]);

  return <WishlistContext.Provider value={value}>{children}</WishlistContext.Provider>;
}

export const useWishlist = () => useContext(WishlistContext);

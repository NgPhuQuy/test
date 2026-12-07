import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from 'react';
import { apiRequest } from '../lib/api';
import type { Cart } from '../lib/types';
import { useAuth } from './AuthContext';

interface CartContextValue {
  cart: Cart;
  loading: boolean;
  totalItemsCount: number;
  refreshCart: () => Promise<Cart>;
  addToCart: (skuId: string, quantity: number) => Promise<Cart>;
  updateQuantity: (itemId: string, quantity: number, expectedVersion: number) => Promise<Cart>;
  removeItem: (itemId: string) => Promise<void>;
  clearCart: () => Promise<void>;
}

const EMPTY_CART: Cart = { cartId: null, items: [] };
const CartContext = createContext<CartContextValue | null>(null);

export function CartProvider({ children }: { children: ReactNode }) {
  const { isAuthenticated, hasPermission } = useAuth();
  const [cart, setCart] = useState<Cart>(EMPTY_CART);
  const [loading, setLoading] = useState(false);

  const canUseCart = isAuthenticated && hasPermission('CART_READ_SELF');

  const refreshCart = useCallback(async () => {
    if (!canUseCart) {
      setCart(EMPTY_CART);
      return EMPTY_CART;
    }
    setLoading(true);
    try {
      const data = await apiRequest<Cart>('/api/cart');
      setCart(data);
      return data;
    } finally {
      setLoading(false);
    }
  }, [canUseCart]);

  useEffect(() => {
    void refreshCart().catch(() => {
      setCart(EMPTY_CART);
    });
  }, [refreshCart]);

  const addToCart = useCallback(async (skuId: string, quantity: number) => {
    const updated = await apiRequest<Cart>('/api/cart/items', {
      method: 'POST',
      body: { skuId, quantity },
    });
    setCart(updated);
    return updated;
  }, []);

  const updateQuantity = useCallback(
    async (itemId: string, quantity: number, expectedVersion: number) => {
      const updated = await apiRequest<Cart>(`/api/cart/items/${itemId}`, {
        method: 'PATCH',
        body: { quantity, expectedVersion },
      });
      setCart(updated);
      return updated;
    },
    [],
  );

  const removeItem = useCallback(
    async (itemId: string) => {
      await apiRequest<void>(`/api/cart/items/${itemId}`, { method: 'DELETE' });
      await refreshCart();
    },
    [refreshCart],
  );

  const clearCart = useCallback(async () => {
    await apiRequest<void>('/api/cart/items', { method: 'DELETE' });
    setCart((prev) => ({ cartId: prev.cartId, items: [] }));
  }, []);

  const totalItemsCount = useMemo(
    () => cart.items.reduce((sum, item) => sum + item.quantity, 0),
    [cart.items],
  );

  const value = useMemo<CartContextValue>(
    () => ({
      cart,
      loading,
      totalItemsCount,
      refreshCart,
      addToCart,
      updateQuantity,
      removeItem,
      clearCart,
    }),
    [cart, loading, totalItemsCount, refreshCart, addToCart, updateQuantity, removeItem, clearCart],
  );

  return <CartContext.Provider value={value}>{children}</CartContext.Provider>;
}

export function useCart(): CartContextValue {
  const ctx = useContext(CartContext);
  if (!ctx) {
    throw new Error('useCart must be used within CartProvider');
  }
  return ctx;
}

// product.stock is [{ size, color, quantity }], or null/undefined when stock isn't tracked (never sells out).
export const LOW_STOCK = 5;

// Pieces left in a size and colour; null when not tracked.
export function stockFor(product, size, color) {
  if (!product.stock) return null;
  return product.stock.find((s) => s.size === size && s.color === color)?.quantity ?? 0;
}

export const canBuy = (product, size, color) => Boolean(product.sizes?.includes(size)) && stockFor(product, size, color) !== 0;

export const totalStock = (product) => (product.stock ? product.stock.reduce((n, s) => n + s.quantity, 0) : null);

export const isSoldOut = (product) => totalStock(product) === 0;

// Start on a colour that can be bought, if there is one.
export const firstColor = (product) =>
  (product.colors?.find((c) => product.sizes?.some((s) => canBuy(product, s, c.name))) ?? product.colors?.[0])?.name ?? 'Default';

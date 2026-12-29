declare global {
  var cartatiApiOrigin: string | undefined;
  var cartatiShopOrigin: string | undefined;
}

const shopOrigin = globalThis.cartatiShopOrigin ?? 'http://localhost:4200';

export const SHOP_PAYMENT_URL = new URL('/paiement/', shopOrigin).href;

export const NATIVE_API_ORIGIN = globalThis.cartatiApiOrigin;

import { HttpInterceptorFn } from '@angular/common/http';
import { Capacitor } from '@capacitor/core';

import { NATIVE_API_ORIGIN } from './config';

/** Browser builds keep using their same-origin reverse proxy. */
export const nativeApiInterceptor: HttpInterceptorFn = (request, next) => {
  if (!Capacitor.isNativePlatform() || !request.url.startsWith('/api/')) {
    return next(request);
  }
  if (!NATIVE_API_ORIGIN) {
    throw new Error('Configure CARTATI_API_ORIGIN before building the mobile app.');
  }
  return next(request.clone({ url: new URL(request.url, NATIVE_API_ORIGIN).href }));
};

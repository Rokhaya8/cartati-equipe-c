# Porteur mobile

The existing holder app uses Ionic standalone and builds into a Capacitor shell.
Use the public HTTPS holder origin for API calls and the shop origin for the OTP
return link. The Android and iOS platform projects are included.

```sh
npm ci
CARTATI_API_ORIGIN=https://porteur.example.org CARTATI_SHOP_ORIGIN=https://shop.example.org node scripts/build-mobile.mjs
npx cap sync android
npx cap open android
```

Use `ios` for the iOS target on a machine with Xcode and the required toolchain.
After web changes, rebuild the assets and run `cap sync`. Device acceptance covers login, cards, messages, wallet enrollment
and QR payment against the same demo backend.

The native configuration enables Capacitor HTTP so the packaged holder can call
the configured HTTPS API with its existing Angular client. [Capacitor HTTP documentation](https://capacitorjs.com/docs/v8/apis/http)

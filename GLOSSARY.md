# Alfie Android

A native Android storefront for a fashion retailer, backed by a GraphQL BFF that fronts a commerce
platform. This glossary fixes the vocabulary used across the app and its tests.

## Language

### Shopping

**Bag**:
The shopper's collection of variants they intend to buy, with a quantity for each. The domain and
UI name for it.
_Avoid_: basket, cart (except for the BFF resource below)

**Bag line**:
One variant in the Bag, with its quantity. Adding a variant already in the Bag raises that line's
quantity rather than adding a second line.
_Avoid_: bag product, bag item, cart item (the BFF's name for it)

**Cart**:
The BFF resource that stores a Bag on the server. The Bag's source of truth.
_Avoid_: server bag, remote bag

**Cart id**:
The identifier that ties a device to its Cart. Whoever holds it can read and change that Cart.
_Avoid_: cart token, cart key, bag id

**Wishlist**:
The products a shopper has saved for later, kept on this device and keyed by product slug. It holds
products, not variants: saving a Bag line Wishlists its product.
_Avoid_: favourites, saved items, wish list

**Wishlisted**:
A product that is on the Wishlist. Toggling a Wishlisted product removes it.
_Avoid_: favourited, liked, saved

### Test backends and builds

**Mock BFF**:
The BFF running on its mock platform: a fixed, seeded catalogue and in-memory carts, with no
commerce platform behind it. What integration and UI tests run against.
_Avoid_: fake backend, stub server, local BFF (a local BFF may be Live)

**Live BFF**:
The BFF fronting a real commerce platform's store, whose catalogue, stock and menus change outside
our control.
_Avoid_: real backend, prod BFF (Live includes dev and pre-prod stores)

**Seed anchor**:
A named piece of Mock BFF data that the BFF promises to keep stable. The only Mock BFF data a test
may pin to; anything else may change without notice.
_Avoid_: fixture, test product, seed data (in general)

**UI test build**:
The app variant the UI journeys run against: debug-derived, never distributed, with analytics and
crash reporting switched off.
_Avoid_: test flavour, UI test signal (the iOS mechanism), test mode

### Customers

**Shopper**:
Anyone using the app, signed in or not.
_Avoid_: user, visitor

**Customer**:
A shopper's account at the commerce platform: what a shopper signs in to.
_Avoid_: account, member, user

**Sign in**:
The shopper proving on this device that they are a Customer, so the app acts for that Customer.
_Avoid_: log in, login (except when naming BFF operations)

**Sign out**:
The shopper ending their sign-in on this device, so the app no longer acts for a Customer.
_Avoid_: log out, logout (except when naming BFF operations)

**Signed in**:
The app is acting for a Customer.
_Avoid_: logged in, authenticated

**Signed out**:
The app is acting for a shopper with no Customer.
_Avoid_: logged out, anonymous

**Sign-in expiry**:
A Customer's sign-in ending without the shopper signing out, because the platform or the BFF ended it.
_Avoid_: session timeout, forced logout, kicked out

**Sign-in method**:
How the platform lets a shopper sign in: Password sign-in or Hosted sign-in. The platform decides, not the shopper.
_Avoid_: login type, auth flow, login flow

**Password sign-in**:
Signing in by typing an email and password into our own screen.
_Avoid_: native login, credentials login

**Hosted sign-in**:
Signing in on the platform's own page, opened in an in-app browser, which hands the shopper back when done.
_Avoid_: web login, OAuth login, SSO

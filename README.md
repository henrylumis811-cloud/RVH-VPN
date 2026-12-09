# RVH VPN

## Current checkpoint: Integration 1.13 (DNS interception and proxy routing)

Integration 1.13 addresses the first on-device failure reported after Integration 1.12: Android reported that the VPN service started, but hostname lookups failed during HTTPS traffic verification. The Xray configuration now routes DNS packets from the Android TUN through Xray's DNS outbound before the general VLESS routing rule. The built-in DNS servers use regular DoH URLs so their upstream requests follow Xray routing instead of using local-mode direct connections.

Added regression assertions for DNS outbound creation, DNS rule ordering, port-53 matching, and the configured DoH endpoints. This is a targeted configuration correction; it is **not yet verified by GitHub Actions or a physical-device tunnel test**. A successful build will still need on-device verification of DNS, VLESS/REALITY connectivity, and actual proxied traffic.


RVH VPN is a dedicated Android client for the RVH Xray server.

## Current checkpoint: Integration 1.6 (libXray checkout reliability)

Integration 1.6 fixes the GitHub Actions source-fetch failure by checking out the official `v26.11.9` release tag instead of passing the abbreviated commit `5a0f7d8` as a checkout ref. The workflow then verifies that the fetched tag resolves to the expected commit prefix before compiling libXray. The native AAR compilation and physical-device tunnel test are still required before the tunnel can be called operational.

### Integration 1.6 additions
- Replaced the abbreviated SHA checkout ref with the explicit upstream tag `refs/tags/v26.11.9`, which GitHub Actions can resolve as a tag ref.
- Made shallow tag fetching explicit and disabled persisted checkout credentials for the third-party source checkout.
- Added a guard that fails immediately if `v26.11.9` no longer resolves to commit prefix `5a0f7d8`, preserving the intended source pin.
- Updated the native dependency notes to document the tag plus commit verification.

This corrects the failure shown in the December 8 Actions log. It has not yet been confirmed by a new GitHub Actions run.

## Integration 1.5 (native lifecycle and Android VPN service hardening)

This checkpoint strengthens failure recovery around libXray shutdown, corrects the Android 14+ foreground-service type for an active VPN, and fixes the CI Gradle distribution version. The native AAR compilation and physical-device tunnel test are still required before the tunnel can be called operational.

### Integration 1.5 additions
- The coordinator now requires an explicit native `running=false` state before releasing the TUN descriptor or DNS override. If shutdown cannot be confirmed, it retains those resources and allows a later stop retry.
- DNS reset and TUN close ownership flags are cleared only after their respective cleanup succeeds, so failed cleanup can be retried.
- Startup rollback handles partially installed DNS and uncertain native startup without prematurely releasing the TUN descriptor.
- The foreground service keeps its coordinator alive after an uncertain shutdown; the UI exposes a retry-cleanup action instead of discarding the native owner or falsely claiming a new connection is ready.
- A failed/uncertain state locks profile editing until cleanup is retried, preventing profile changes while native resources may still be active.
- The VPN service now declares `systemExempted` with `FOREGROUND_SERVICE_SYSTEM_EXEMPTED`, the Android foreground-service category explicitly documented for qualifying active VPN apps.
- GitHub Actions now installs Gradle 8.13, the documented minimum for Android Gradle Plugin 8.13, rather than requesting a non-standard 8.13.2 Gradle distribution.
- Added regression tests for partial DNS setup, unconfirmed native shutdown, retrying cleanup, unavailable native state and failed TUN closure.
- The main screen now explicitly warns that this checkpoint routes IPv4 only; IPv6 traffic is not yet included in the VPN. Do not treat this version as an IPv6 leak-protected full-device tunnel.
- Android app version is now 1.5.0 (versionCode 15).

### Integration 1.4 additions
- Server address validation now rejects malformed IP literals, URL schemes and paths before Xray config generation.
- Client UUID validation requires canonical 36-character UUID formatting rather than accepting Java's abbreviated UUID forms.
- REALITY public-key validation decodes the base64url value, checks for exactly 32 bytes and enforces canonical unpadded encoding.
- Added regression tests for malformed addresses, abbreviated UUIDs and malformed base64url keys.
- Android app version is now 1.4.0 (versionCode 14).

### Implemented
- Kotlin + Jetpack Compose Material 3 application shell
- RVH dark navy / electric blue visual system
- Editable VLESS + REALITY connection profile
- Input validation for server, UUID, port, SNI, public key and short ID
- Clear connection states; CONNECTED requires native state confirmation and an HTTPS traffic probe
- Android foreground VPN service lifecycle and notification
- Android Keystore AES-256-GCM encrypted profile storage
- Authenticated profile decryption and corruption/key-loss error handling
- Pure tunnel state machine that only permits CONNECTED after verification
- VLESS + REALITY outbound JSON builder with validation
- Explicit native-engine interface; no fake engine or false connected status
- Single serialized service worker for native start, verification, disconnect and cleanup operations

### Remaining verification
- First GitHub Actions compile/test/APK run against the generated AAR
- First physical-device test of VPN permission, TUN, DNS, HTTPS traffic and disconnect/reconnect
- Longer-duration stability and carrier/network-change testing


## Integration 1.1 — native engine, VPN service and connection flow

This checkpoint moves beyond the integration shell and wires the Android app
through the pinned gomobile API:

- `OfficialLibXrayRuntime` adapts the generated `libXray.LibXray` and
  `libXray.DialerController` bindings. Socket protection is delegated to
  `VpnService.protect(fd)` for both Xray dialer sockets and the Go DNS resolver.
- `RvhVpnService` runs as an Android foreground VPN service, serializes
  start/stop work, establishes the TUN, starts the managed Xray instance,
  checks `getXrayState`, and cleans up the engine, DNS override and TUN handle
  on failure, disconnect, revoke or service destruction.
- The Connect button requests Android VPN consent, saves the profile using the
  encrypted vault, and starts the foreground service. Disconnect stops the
  managed instance and closes the TUN.
- The app does not show CONNECTED merely because `runXray` returned success:
  it also requires `getXrayState.running == true` and a successful HTTPS
  traffic probe through the active VPN route.
- A persistent low-priority notification reports the service state.
- GitHub Actions installs Android platform 35/build tools, builds the pinned
  official AAR, compiles/tests the app, and assembles the debug APK.

The native adapter is written against the official gomobile Java API documented
by XTLS/libXray: `LibXray.invoke`, `registerDialerController`, `setDNS`, and
`resetDNS`; the `DialerController` callback exposes `protectFd(int)`.
The workflow must compile this adapter against the actual generated AAR. A
successful source ZIP check is not a substitute for that CI result.

### Important verification boundary

Integration 1.1 is intended to be the first end-to-end runnable candidate, but
it has **not yet been compiled by your GitHub Actions run or tested on your
Tecno device**. The first CI run must confirm the generated binding signatures
and Android build. The first device run must then verify VPN permission,
TUN startup, DNS, HTTPS traffic and recovery after disconnect/network change.
The app reports CONNECTED only after its current state and HTTPS probe pass;
that probe is a reachability check, not a long-duration stability benchmark.

## Build prerequisites
- Android Studio with Android SDK 35+
- JDK 17
- Gradle 8.13 (or Android Studio's compatible Gradle integration)

Open this directory as an Android project. The source ZIP is deliberately
structured with project files at its root.

## Security notes
- Profile data is encrypted with AES-256-GCM.
- The AES key is generated and held by Android Keystore; it is not stored in app preferences.
- If Android invalidates the Keystore key (for example after certain device security changes),
  the app reports that the profile cannot be decrypted and asks the owner to re-enter it.
- The client UUID is never hardcoded in the source.

## Server profile
The server address and public REALITY parameters are prefilled as convenience
defaults. The client UUID is intentionally blank and must be entered by the
owner. Never put the REALITY private key in the Android client.


## Foundation 0.5 boundary
This checkpoint generates and unit-tests the VLESS + REALITY Xray outbound
configuration. It does **not** include the native libXray AAR, a TUN-to-Xray
file-descriptor bridge, or a running tunnel. The app must not be treated as a
working VPN until those pieces are integrated and end-to-end traffic is tested.


## Foundation 0.5 — Android TUN and libXray API boundary
- Adds an Android `VpnService.Builder` TUN interface controller with dual-stack
  addresses, DNS and default routes.
- Adds typed libXray API v3 request generation for `runXray`, `stopXray`,
  and `getXrayState`.
- The service intentionally does not establish a TUN yet. Establishing it
  before a packet engine consumes the descriptor would interrupt/blackhole
  device traffic.
- The native `libXray.aar`, `ProtectFd` callback implementation, and actual
  start/stop orchestration remain outstanding. No live VPN is included.


## Foundation 0.5 — native runtime orchestration boundary
- Adds root `env.xray.tun.fd` injection into the Xray config, matching current
  libXray/Xray Android guidance (the top-level Invoke envelope `env` is ignored).
- Adds a typed adapter contract for Android libXray `RegisterDialerController`,
  `SetDNS`, `Invoke`, and `ResetDNS`.
- Adds serialized TUN/Xray start and stop orchestration, state confirmation,
  stale/duplicate start prevention, and rollback on startup failure.
- Adds an Android TUN handle adapter that retains the ParcelFileDescriptor
  until shutdown.
- The actual generated `libXray.aar` and concrete adapter implementation are
  not bundled in this checkpoint. This remains integration-ready architecture,
  not a live VPN. The Android service/UI is not yet wired to it.


## Foundation 0.6 — evidence-led tunnel preparation

- IPv6 default routing is now **disabled by default**. The working reference
  VPN report showed an IPv4 default route and an unreachable IPv6 default
  route, while the failed NPV attempt installed an IPv6 route through TUN.
  This is a controlled experiment, not a proven root cause. Dual-stack can be
  enabled explicitly for later testing.
- Added unit coverage for the IPv4-first default and explicit IPv6 opt-in.
- Confirmed the current official XTLS/libXray API v3 contract: `Invoke`
  receives `runXray` JSON with `xrayJson`; the runtime TUN descriptor belongs
  in the Xray config root `env` as `xray.tun.fd`; Android `RegisterDialerController`
  and `SetDNS` use a `ProtectFd` callback; DNS reset must happen after Xray
  stops. `SetTunFd` is no longer part of the current API.
- The `libXray.aar` is still not bundled, and the Android wrapper's generated
  Java/Kotlin binding signatures have not been compiled against this project.
  Therefore no native adapter or live connection is claimed in this checkpoint.

## Native integration gate

Before enabling the Connect action, the next integration checkpoint must:
1. Pin and bundle one official libXray Android AAR (one Go runtime only).
2. Compile a concrete adapter against that exact AAR, implementing
   `ProtectFd`, `RegisterDialerController`, `SetDNS`, `Invoke`, and `ResetDNS`.
3. Wire a foreground `VpnService` lifecycle to the coordinator and handle
   permission, revoke, process death, and cleanup.
4. Start Xray with the TUN fd injected into the config root `env`.
5. Verify the managed Xray state, then perform a real end-to-end traffic and
   DNS check before showing CONNECTED.

Official API reference: https://github.com/XTLS/libXray


## Foundation 0.7 — real Xray TUN inbound

A source review against the current Xray TUN inbound documentation found a
critical missing piece in the earlier config builder: it injected the Android
TUN descriptor into `env.xray.tun.fd`, but did not declare an Xray `tun`
inbound. The descriptor alone is not enough to tell Xray to consume packets.

This checkpoint corrects that:
- Adds an Xray `tun` inbound tagged `rvh-tun`, with port `0` and MTU `1500`.
- Routes TCP and UDP traffic arriving from that inbound to `rvh-proxy`.
- Keeps the Android TUN descriptor in the Xray config root `env` as a string,
  and rejects negative descriptors.
- Updates the IPv4-first unit-test expectation to match Foundation 0.6's
  intended default (IPv6 disabled).

The configuration shape follows the official Xray TUN inbound guide and its
Android FD handoff instructions. The actual generated configuration still
needs to be accepted by the pinned libXray/Xray build, then exercised on a
device. No native engine or successful tunnel is claimed yet.

## Next integration boundary

The next step is to pin/build the official `libXray` Android AAR and compile
against its generated bindings before writing the concrete Kotlin adapter.
The official wrapper exposes `Invoke`, Android `RegisterDialerController`,
`SetDNS`, and `ResetDNS`; `SetDNS` must be called before `runXray`, and
`ResetDNS` only after `stopXray`. Only one independently built Go runtime may
be loaded in the app process.


## Foundation 0.8 — native integration staging

- Added an optional `app/libs/*.aar` Gradle file dependency so the official
  libXray Android AAR can be added without changing dependency declarations.
- Added `app/libs/README.md` with the exact upstream build target, version
  alignment, API integration order, and a requirement to inspect generated
  binding signatures rather than guessing package names.
- Added `AndroidSocketProtector`, a concrete Android `VpnService.protect(fd)`
  adapter for the official libXray `ProtectFd` callback. Invalid descriptors
  fail closed.
- Added an explicit `name: rvh-tun` to the Xray TUN inbound, and extended the
  config test to assert it.

The official Xray TUN documentation confirms that Android supplies a
`VpnService` TUN descriptor through `xray.tun.fd`; Xray duplicates the
descriptor for its own use. It also warns that unprotected Xray uplink sockets
can loop back into the TUN. The app's ProtectFd callback is therefore a
required part of the native adapter, not an optional optimization.

The actual AAR is not included because this environment cannot reach GitHub
from the build container and no upstream AAR was supplied. No generated
binding names, native adapter, build success, or live connection are claimed.


## Foundation 0.9 — current REALITY client schema

- Updated the generated outbound to emit the current REALITY client field
  `password` (the server's X25519 public key value) instead of the legacy
  `publicKey` field.
- Extended the config unit test to require `password` and reject emission of
  the legacy field.
- Pinned the intended native library provenance in `app/libs/README.md`:
  libXray release `v26.11.9`, GitHub commit `5a0f7d8`, with Xray-core `v26.11.9`.

The current Xray documentation marks `password` as the required client-side
field and explains that it contains the server's public key; the older field
name was renamed. The underlying value already stored by RVH VPN remains the
same; no private key is added to the app.

The current libXray Invoke source also confirms that `runXray` returns a
successful no-data response, while `getXrayState` returns `data.running`.
The existing coordinator's separate start and state checks match that
contract. The native AAR and concrete gomobile binding adapter are still
outstanding, so this is not yet a live tunnel.


## Integration 1.0 — GitHub builds the native engine and Android app

The repository now includes `.github/workflows/android-ci.yml`. On a push to
`main`/`master`, a pull request, or manual dispatch, GitHub Actions checks out
the official XTLS/libXray source at pinned commit `5a0f7d8` (release
`v26.11.9`), builds its Android AAR using the upstream build script, places the
AAR into `app/libs`, runs Android unit tests, and assembles a debug APK. The
APK and AAR are uploaded as workflow artifacts. No local Android build setup
is required for this pipeline.

This checkpoint makes the build reproducible on GitHub; it does not by itself
complete the concrete gomobile binding adapter, foreground VPN lifecycle, or
real-device traffic verification. The UI must not claim CONNECTED until those
steps are integrated and the native engine's running state and traffic are
verified.


## Integration 1.2 — lifecycle and traffic-check hardening

- Service destruction now queues native/TUN cleanup on the same serialized worker instead of closing the TUN concurrently with an in-flight libXray call. The worker drains cleanup rather than being interrupted with `shutdownNow()`.
- A start task queued just before service destruction now exits without starting a new tunnel.
- The persistent notification remains ongoing through connecting, verifying, connected and disconnecting phases.
- Traffic verification now has two independent HTTPS probes (Cloudflare trace and Google's 204 endpoint). A failure at one endpoint no longer automatically declares the tunnel dead; if both fail, the UI receives a concise failure reason.
- The verifier documentation explicitly limits what the probe proves: reachability through the active VPN route, not throughput or long-duration stability.
- The profile editor is locked while the tunnel is connecting or connected, preventing the displayed profile from drifting away from the active native configuration.
- Android 13+ is asked for notification permission on the first connection attempt; declining it does not block the VPN, but Android may hide the persistent notice from the notification drawer.
- The header status chip now distinguishes secure, linking, closing and attention states.
- Android app version is now 1.2.0 (versionCode 12).

The native AAR adapter is still awaiting the first GitHub Actions compile, and the tunnel still requires physical-device validation. This checkpoint does not claim either has passed.


## Integration 1.4 — profile validation is stricter

Profile validation now rejects malformed server addresses before they reach Xray, requires canonical UUID formatting, and checks that the REALITY public key decodes to exactly 32 bytes with canonical base64url encoding. Regression tests cover these boundaries. This catches common profile-entry mistakes locally; it does not prove that the remote server credentials or network path are correct.

## Integration 1.3 — cleanup failures are no longer hidden

- Native stop, DNS reset and Android TUN descriptor closure are all attempted during shutdown, even if an earlier cleanup step fails.
- DNS reset and TUN close failures are now reported instead of being silently swallowed; multiple failures are preserved as suppressed exceptions.
- Startup rollback preserves cleanup failures alongside the original startup exception.
- Initial Integration 1.3 cleanup behavior attempted TUN closure even when native stop failed. Integration 1.5 supersedes that behavior: if native shutdown cannot be confirmed, it retains the TUN and DNS resources for a safe retry rather than risking a live native engine using a closed descriptor.
- Android app version is now 1.3.0 (versionCode 13).

Build and physical-device verification remain outstanding; this is a source checkpoint, not a claim that the native app has already passed CI or connected on a phone.

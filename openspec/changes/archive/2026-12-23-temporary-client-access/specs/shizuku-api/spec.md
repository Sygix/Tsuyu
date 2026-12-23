## MODIFIED Requirements

### Requirement: Full UserService lifecycle
Tsuyu SHALL support upstream bind, peek, unbind and removal semantics, tags, version replacement, daemon and non-daemon lifetime, process naming, Context/no-arg constructors and supported ABI/debug options. A service SHALL load only code belonging to the authorized caller and attach using an unforgeable launch token. Daemon mode SHALL NOT extend access past the expiration of a connection-limited grant.

#### Scenario: Demo service runs as shell
- **WHEN** the upstream demo calls `Shizuku.bindUserService`
- **THEN** its connection receives its own IUserService binder and the demo service reports shell uid and can load its native library

#### Scenario: Peek and unbind
- **WHEN** a client peeks an absent/existing service or unbinds with remove false/true
- **THEN** upstream absent/version results, callback detach and service destruction behavior are preserved

#### Scenario: Version and client death
- **WHEN** an authorized client changes its service version or dies
- **THEN** incompatible service instances are replaced, non-daemon services without clients are destroyed and daemon instances survive an ordinary disconnect while authorization remains effective; removal, server death, revocation or applicable expiry ends them

#### Scenario: Last connection-limited client disconnects
- **WHEN** the last verified client connection in a connection-limited access group disconnects while Tsuyu stays live and the group has a daemon UserService
- **THEN** the grant expires and the daemon process and binder are terminated; a reattached client observes denial from `checkSelfPermission()` and cannot peek or bind the UserService without a new grant

#### Scenario: Refusal or spoofed component
- **WHEN** access is refused/revoked or a service request names another uid's package or a forged attachment token
- **THEN** no UserService is launched or attached for that request

#### Scenario: Missing service or ABI
- **WHEN** the requested class, supported constructor, executable or required platform loading facility is absent
- **THEN** Tsuyu reports a service-launch error and removes the failed pending instance rather than leaving a permanent starting record

#### Scenario: Service attachment timeout
- **WHEN** the launched service does not attach within its startup deadline
- **THEN** its pending record and owned process are cleaned up and a later bind can retry

#### Scenario: UserServices after reboot
- **WHEN** the TV reboots and a client reconnects to Tsuyu
- **THEN** old service binders are dead and a new authorized bind can launch a new service; daemon mode does not imply reboot survival

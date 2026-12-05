# Dormant native customer vault fixture

This test branch deliberately does not enable native OTP mode, modify the regular
login/ViewModel, register an HTTP route, or use a web session cookie. The app
must keep using its existing login until Core advertises scoped resources after
authorization, identity recovery/revocation, registration, and proxy checks.

The paired item uses a new Android AES-GCM SecureStore slot. Both tokens,
owner binding and expiry timestamps are replaced as one committed record.
The coordinator must be single per account-store process. It accepts a
strict integer server_time from the response via the dormant wire parser,
to be supplied via a future bound transport (not local system clock), refuses mismatched token selectors and any changed absolute expiry,
and requires a durable erase before a single-use rotate. Lost successful
responses, invalid rotations, uncertain local writes, and process loss
during rotation result in interactive sign-in, never retry of the old pair.

Once explicitly scoped routes are ready: native JSON OTP verify must be
explicitly opted in with Boolean native_session, then accept the nested pair.
Refresh/revoke only over exact expected HTTPS origin with no redirects
or fallback to legacy auth; use current native bearer in the appropriate
Authorization header. Refresh response is a direct pair. Revocation is a
server operation; local clear alone does not verify revocation. No actual
transport, app login or release is implemented by this branch.

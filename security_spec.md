# QuickServe Firestore Security Specification

## 1. Data Invariants
1. **Strict Authentication**: Unauthenticated callers (`request.auth == null`) cannot read or write any collection.
2. **PII Isolation (`/users/{userId}`)**: Customer PII (`email`, `mobileNumber`, `address`, `location`) can only be read (`get`) by the owning user (`request.auth.uid == userId`) or a verified admin (`isAdmin()`). Collection-wide `list` is prohibited.
3. **Registration Prerequisite for Bookings (`/bookings/{bookingId}`)**: Creating a booking requires an existing `/users/{request.auth.uid}` profile with `registrationCompleted == true`.
4. **Initial & Terminal Booking States**: Every newly created booking must start with `status == 'PENDING'`. Once a booking transitions to `'CONFIRMED'`, `'REJECTED'`, or `'CANCELLED'`, non-admin actors cannot mutate it further.
5. **Admin Protection (`/service_configs/{serviceId}`, `/admins/{adminId}`)**: Only verified admins (`manu9611012340@gmail.com` with `email_verified == true`, or UIDs in `/admins/{uid}`) can write global `service_configs`. Only the bootstrapped admin can grant `/admins/{adminId}`.
6. **Zero `get()`/`exists()` in `allow list`**: List queries evaluate `resource.data` (`existing()`) and token claims exclusively.

## 2. The Dirty Dozen Payloads
1. **Unauthenticated Profile Read**: `unauth.collection('users').doc('alice').get()` -> REJECTED.
2. **Cross-User PII Leak**: Bob reading `/users/alice` -> REJECTED.
3. **Shadow Ghost Field on Profile**: Alice writing `isAdmin: true` to `/users/alice` -> REJECTED (`hasOnly`).
4. **Email Spoofing Attack**: Caller with `email: 'manu9611012340@gmail.com'` and `email_verified: false` writing `/service_configs/service_1` -> REJECTED.
5. **Self-Assigned Admin Escalation**: Regular user creating `/admins/bob` -> REJECTED.
6. **Unregistered Customer Booking**: Signed-in user without `/users/{uid}` creating `/bookings/b1` -> REJECTED (`exists` + `registrationCompleted == true`).
7. **Identity Spoofing on Booking**: Alice creating `/bookings/b1` with `userId: 'bob'` -> REJECTED.
8. **State Shortcutting on Booking Create**: Alice creating `/bookings/b1` with `status: 'CONFIRMED'` -> REJECTED.
9. **Unfiltered Bookings Scrape**: Alice calling `db.collection('bookings').get()` without `.where('userId', '==', aliceUid)` -> REJECTED.
10. **Cross-User Booking Read/Update**: Bob reading or confirming Alice's booking when not assigned -> REJECTED.
11. **Terminal State Re-Mutation**: Mutating a `'CONFIRMED'` or `'REJECTED'` booking by non-admin -> REJECTED.
12. **Resource/Value Poisoning**: Oversized string (>500 chars) or mutating immutable `createdAt`/`serviceId` on update -> REJECTED.

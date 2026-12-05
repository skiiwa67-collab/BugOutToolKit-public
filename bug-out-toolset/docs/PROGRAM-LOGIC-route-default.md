### Authority route default (replaces any 'hard-lock' wording)
- The authority route is the DEFAULT for everyone in its geofence, not a lock. Only a verified pass from an equal or higher tier with jurisdiction over the same area can replace it.
- Anyone can pick another route for themselves at any time. It's logged and never changes anyone else's default. The family reunion override is one case of this. Leaving the default shows a warning but is never blocked.
- The default shows its age. It goes to 'STALE, VERIFY' after the TTL (placeholder: 30 min near an active hazard front, 2 h otherwise), or right away when newer verified hazard data intersects it. Unverified reports only add a flag. Expiry never removes a route. It stays visible and followable, marked STALE/UNVERIFIED with its last-verified time, until a verified replacement arrives.
- Routes are signed, with an HLC time and an expiry, so replays arrive stale.

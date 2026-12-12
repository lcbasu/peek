Peek {{TAG}}: check any Solana token from any app's text menu. Android 10+.

**Install:** download `peek-{{TAG}}.apk` on your phone, open it, allow your
browser to install unknown apps when Android asks.

**Verify before installing:**

```sh
sha256sum peek-{{TAG}}.apk   # must print {{SHA256}}
```

Built by the [release workflow](https://github.com/lcbasu/peek/blob/{{TAG}}/.github/workflows/release.yml)
from this tag. Debug-signed with a key made fresh for this build: to upgrade
from an earlier release, uninstall it first.

Peek shows facts, not advice. It reads; it never signs a transaction.

# Contributing to redis-clone

PRs welcome.

## Local development loop

```bash
mvn verify                            # build + run unit tests
mvn -DskipTests package               # build fat jar
java -jar target/redis-clone-1.0.0.jar 6379
redis-cli -p 6379 ping
```

## Where to make changes

| You want to... | Edit |
|---|---|
| Add a new command (e.g. `APPEND`, `STRLEN`) | `ClientHandler.executeCommand` + a `handleX` method |
| Add a new value type (LIST, SET, HASH, ZSET) | `RedisValue.ValueType` + new ops in `DataStore` |
| Change RESP3 instead of RESP2 | `ProtocolParser.parse` + new encode methods. Most clients negotiate via `HELLO`; add that command |
| Change eviction policy default | `RedisServer` constructor passes the policy to `DataStore` |
| Add persistence | New `Persister` class, hooked into `DataStore.set`/`delete`; load on startup |

## PR checklist

- [ ] `mvn verify` is green.
- [ ] New commands have a `ProtocolParserTest`-style test covering encode + a `DataStoreTest`-style test for storage behavior.
- [ ] If you change parsing, ensure inline-command parsing still works (`redis-cli` connect handshake).
- [ ] No `synchronized` blocks on the read path — that's a perf regression.

## License

By submitting a PR you agree the contribution is Apache 2.0. See [LICENSE](LICENSE) and [NOTICE](NOTICE).

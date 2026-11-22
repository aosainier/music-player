import assert from 'node:assert/strict'
import { afterEach, beforeEach, test } from 'node:test'
import { refreshSession, sameSession, sessionIdentity, withSessionLock } from '../src/api/sessionRefresh.js'

const originalNavigator = Object.getOwnPropertyDescriptor(globalThis, 'navigator')
const now = 1_800_000_000_000

function token(userId, family, generation, kind) {
    const payload = { userId, family, jti: generation + '-' + kind }
    return ['header', Buffer.from(JSON.stringify(payload)).toString('base64url'), 'signature'].join('.')
}

function session(generation, expiresAt, userId = '1', family = 'original-session') {
    return {
        userId,
        family,
        expiresAt,
        accessToken: token(userId, family, generation, 'access'),
        refreshToken: token(userId, family, generation, 'refresh')
    }
}

function deferred() {
    let resolve
    let reject
    const promise = new Promise((success, failure) => {
        resolve = success
        reject = failure
    })
    return { promise, resolve, reject }
}

function state(initial, send) {
    let current = initial
    const apply = (value) => { current = value }
    return {
        read: () => current,
        apply,
        start: (expected = initial, rejectedAccess) =>
            refreshSession({
                expected,
                rejectedAccess,
                read: () => current,
                send,
                save: apply,
                invalidate: () => apply(null)
            })
    }
}

beforeEach((context) => {
    let queue = Promise.resolve()
    Object.defineProperty(globalThis, 'navigator', {
        configurable: true,
        value: {
            locks: {
                request: (_, callback) => {
                    const operation = queue.then(callback)
                    queue = operation.catch(() => {})
                    return operation
                }
            }
        }
    })
    context.mock.method(Date, 'now', () => now)
})

afterEach(() => {
    if (originalNavigator) Object.defineProperty(globalThis, 'navigator', originalNavigator)
    else delete globalThis.navigator
})

test('two tabs reuse the result of the first refresh', async () => {
    const original = session(1, now)
    const rotated = session(2, now + 30 * 60_000)
    const attempts = []
    const auth = state(original, async (credential) => {
        attempts.push(credential)
        return rotated
    })

    assert.deepEqual(await Promise.all([auth.start(), auth.start()]), [true, true])
    assert.deepEqual(attempts, [original.refreshToken])
    assert.equal(auth.read(), rotated)
})

test('after a background delay over 30 seconds, a queued tab uses the latest stored generation', async () => {
    let clock = now
    Date.now.mock.mockImplementation(() => clock)
    const blocking = deferred()
    const lock = withSessionLock(() => blocking.promise)
    const previous = session(2, now)
    const latest = session(3, now + 90_000)
    const attempts = []
    const auth = state(previous, async (credential) => {
        attempts.push(credential)
        throw new Error('unexpected refresh')
    })
    const waiting = auth.start()

    clock += 31_000
    auth.apply(latest)
    blocking.resolve()
    await lock

    assert.equal(await waiting, true)
    assert.deepEqual(attempts, [])
    assert.equal(auth.read(), latest)
})

test('a queued tab sends generation 3 when its access is also expired', async () => {
    const blocking = deferred()
    const lock = withSessionLock(() => blocking.promise)
    const previous = session(2, now)
    const latest = session(3, now - 1)
    const rotated = session(4, now + 30 * 60_000)
    const attempts = []
    const auth = state(previous, async (credential) => {
        attempts.push(credential)
        return rotated
    })
    const waiting = auth.start()
    auth.apply(latest)
    blocking.resolve()
    await lock

    assert.equal(await waiting, true)
    assert.deepEqual(attempts, [latest.refreshToken])
    assert.equal(auth.read(), rotated)
})

test('a 401 for a superseded access token reuses the current generation', async () => {
    const previous = session(1, now)
    const latest = session(2, now + 120_000)
    const auth = state(latest, async () => assert.fail('request should reuse the newer access token'))
    assert.equal(await auth.start(previous, previous.accessToken), true)
    assert.equal(auth.read(), latest)
})

test('a paused tab cannot refresh after another tab has logged out or switched account', async () => {
    for (const replacement of [null, session(1, now + 120_000, '2', 'other-account')]) {
        const previous = session(1, now)
        const blocking = deferred()
        const lock = withSessionLock(() => blocking.promise)
        const auth = state(previous, async () => assert.fail('request was sent after session change'))
        const waiting = auth.start()

        auth.apply(replacement)
        blocking.resolve()
        await lock
        assert.equal(await waiting, false)
        assert.equal(auth.read(), replacement)
    }
})

test('a late successful refresh cannot revive a logout or overwrite a replacement session', async () => {
    const original = session(1, now)
    for (const replacement of [null, session(1, now + 120_000, '1', 'new-login'), session(1, now + 120_000, '2', 'other-account')]) {
        const started = deferred()
        const result = deferred()
        const auth = state(original, async () => {
            started.resolve()
            return result.promise
        })
        const refresh = auth.start()
        await started.promise
        auth.apply(replacement)
        result.resolve(session(2, now + 120_000))
        assert.equal(await refresh, false)
        assert.equal(auth.read(), replacement)
    }
})

test('current refresh rejection clears the session while a transport error preserves it', async () => {
    const active = session(1, now)
    const invalid = Object.assign(new Error('invalid session'), { response: { status: 401 } })
    const rejected = state(active, async () => { throw invalid })
    await assert.rejects(rejected.start(), (error) => error.sessionInvalid === true)
    assert.equal(rejected.read(), null)

    const offline = new Error('connection interrupted')
    const unavailable = state(active, async () => { throw offline })
    await assert.rejects(unavailable.start(), (error) => error === offline)
    assert.equal(unavailable.read(), active)
})

test('a stale 401 cannot erase the current session', async () => {
    const original = session(1, now)
    const latest = session(2, now + 120_000)
    const started = deferred()
    const result = deferred()
    const auth = state(original, async () => {
        started.resolve()
        return result.promise
    })
    const refresh = auth.start()
    await started.promise
    auth.apply(latest)
    result.reject(Object.assign(new Error('old credential'), { response: { status: 401 } }))
    assert.equal(await refresh, true)
    assert.equal(auth.read(), latest)
})

test('a late successful response cannot overwrite a newer generation of the same session', async () => {
    const original = session(1, now)
    const latest = session(3, now + 120_000)
    const started = deferred()
    const result = deferred()
    const auth = state(original, async () => {
        started.resolve()
        return result.promise
    })
    const refresh = auth.start()
    await started.promise
    auth.apply(latest)
    result.resolve(session(2, now + 120_000))
    assert.equal(await refresh, true)
    assert.equal(auth.read(), latest)
})

test('the response must belong to the session being renewed', async () => {
    const active = session(1, now)
    const otherAccount = session(2, now + 120_000, '2', 'other-account')
    assert.equal(sameSession(active, sessionIdentity(otherAccount.accessToken)), false)
    const auth = state(active, async () => otherAccount)
    await assert.rejects(auth.start(), /会话与请求不一致/)
    assert.equal(auth.read(), active)
})

test('without Web Locks, the same page still serializes refresh requests', async () => {
    Object.defineProperty(globalThis, 'navigator', { configurable: true, value: {} })
    const previous = session(1, now)
    const rotated = session(2, now + 120_000)
    let requests = 0
    const auth = state(previous, async () => {
        requests++
        return rotated
    })
    assert.deepEqual(await Promise.all([auth.start(), auth.start()]), [true, true])
    assert.equal(requests, 1)
})

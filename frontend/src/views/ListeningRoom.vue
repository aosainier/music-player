<template>
    <main class="listening-room">
        <header class="room-heading">
            <div>
                <h1>一起听歌</h1>
                <p v-if="!room">创建房间，或输入好友的邀请码加入。</p>
                <p v-else>
                    邀请码 <strong>{{ room.code }}</strong>
                </p>
            </div>
            <div v-if="room" class="room-actions">
                <el-button @click="copyInvite">复制邀请链接</el-button>
                <el-button @click="leaveRoom">退出房间</el-button>
            </div>
        </header>

        <el-alert v-if="error" :title="error" type="error" show-icon @close="error = ''" />

        <el-card v-if="!room" class="room-entry" shadow="never">
            <el-button type="primary" :loading="busy" @click="enterRoom()">创建房间</el-button>
            <el-form class="join-form" @submit.prevent="enterRoom(inviteCode)">
                <el-input
                    v-model.trim="inviteCode"
                    aria-label="邀请码"
                    placeholder="输入邀请码"
                    maxlength="8"
                />
                <el-button native-type="submit" :disabled="busy || !inviteCode">加入房间</el-button>
            </el-form>
        </el-card>

        <template v-else>
            <section class="now-playing" aria-labelledby="room-now-playing">
                <img
                    v-if="currentSong"
                    :src="coverFor(currentSong)"
                    alt=""
                    @error="handleCoverError"
                />
                <div class="song-heading">
                    <h2 id="room-now-playing">{{ currentSong?.name || '等待播放' }}</h2>
                    <p v-if="currentSong">{{ currentSong.artist || '未知歌手' }}</p>
                    <p v-else>把歌曲加入队列，由房主开始播放。</p>
                </div>
                <div class="room-actions">
                    <el-tag :type="connected ? 'success' : 'warning'" effect="plain">
                        {{ connected ? '已连接' : '正在重连' }}
                    </el-tag>
                    <el-button
                        v-if="currentSong && room.playing && !player.isPlaying"
                        @click="syncAudio(true)"
                    >
                        同步本机播放
                    </el-button>
                    <el-button
                        v-if="isHost && currentSong"
                        type="primary"
                        :disabled="!connected"
                        @click="toggleRoomPlayback"
                    >
                        {{ room.playing ? '暂停' : '播放' }}
                    </el-button>
                </div>
            </section>

            <div class="room-grid">
                <el-card shadow="never">
                    <template #header><h2>播放队列</h2></template>
                    <ul v-if="room.queue.length" class="song-list">
                        <li v-for="song in room.queue" :key="song.id" class="song-row">
                            <div class="song-label">
                                <strong>{{ song.name }}</strong
                                ><span>{{ song.artist || '未知歌手' }}</span>
                            </div>
                            <el-tag v-if="sameId(song.id, room.songId)" effect="plain"
                                >当前歌曲</el-tag
                            >
                            <el-button
                                v-else-if="isHost"
                                text
                                type="primary"
                                :disabled="!connected"
                                @click="startSong(song)"
                            >
                                播放
                            </el-button>
                            <el-button
                                v-if="isHost || !sameId(song.id, room.songId)"
                                text
                                :disabled="!connected"
                                @click="send({ type: 'REMOVE', songId: song.id })"
                            >
                                移除
                            </el-button>
                        </li>
                    </ul>
                    <p v-else class="muted">队列暂无歌曲</p>

                    <el-form class="search-form" @submit.prevent="findSongs">
                        <el-input
                            v-model.trim="keyword"
                            aria-label="搜索歌曲"
                            placeholder="搜索歌曲或歌手"
                            maxlength="100"
                        />
                        <el-button native-type="submit" :loading="searching" :disabled="!keyword"
                            >搜索</el-button
                        >
                    </el-form>
                    <p v-if="searched && !results.length" class="muted">没有找到歌曲</p>
                    <ul v-if="results.length" class="song-list search-results">
                        <li v-for="song in results" :key="song.id" class="song-row">
                            <div class="song-label">
                                <strong>{{ song.name }}</strong
                                ><span>{{ song.artist || '未知歌手' }}</span>
                            </div>
                            <el-button
                                text
                                type="primary"
                                :disabled="!connected || queueIds.has(String(song.id))"
                                @click="send({ type: 'ADD', songId: song.id })"
                            >
                                {{ queueIds.has(String(song.id)) ? '已在队列' : '加入队列' }}
                            </el-button>
                        </li>
                    </ul>
                </el-card>

                <div class="room-sidebar">
                    <el-card shadow="never">
                        <template #header
                            ><h2>房间成员（{{ room.members.length }}）</h2></template
                        >
                        <ul class="member-list">
                            <li v-for="member in room.members" :key="member.userId">
                                {{ memberLabel(member.userId) }}
                                <el-tag v-if="sameId(member.userId, room.hostId)" size="small"
                                    >房主</el-tag
                                >
                            </li>
                        </ul>
                    </el-card>

                    <el-card shadow="never">
                        <template #header><h2>房间聊天</h2></template>
                        <div ref="chatLog" class="chat-log" role="log" aria-label="房间聊天记录">
                            <p v-if="!room.messages.length" class="muted">还没有消息</p>
                            <div
                                v-for="message in room.messages"
                                :key="[message.userId, message.sentAt].join(':')"
                                class="chat-message"
                            >
                                <div>
                                    {{ memberLabel(message.userId) }} ·
                                    {{ messageTime(message.sentAt) }}
                                </div>
                                <p>{{ message.text }}</p>
                            </div>
                        </div>
                        <el-form class="chat-form" @submit.prevent="sendMessage">
                            <el-input
                                v-model="draft"
                                aria-label="聊天消息"
                                placeholder="说点什么…"
                                maxlength="300"
                            />
                            <el-button
                                native-type="submit"
                                type="primary"
                                :disabled="!connected || !draft.trim()"
                                >发送</el-button
                            >
                        </el-form>
                    </el-card>
                </div>
            </div>
        </template>
    </main>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { useRoute, useRouter } from 'vue-router'
import { createRoom, getRoomTicket, joinRoom } from '../api/listeningRoom'
import { currentSession, sameSession } from '../api/sessionRefresh'
import { searchSongs } from '../api/song'
import { handleCoverError } from '../utils/cover'
import { player } from '../utils/player'
import {
    acceptsRoomSnapshot,
    nextRoomSong,
    roomClockOffset,
    roomPlayback,
    roomPosition
} from '../utils/roomPlayback'

const route = useRoute()
const router = useRouter()
const session = currentSession()
const room = ref(null)
const inviteCode = ref('')
const busy = ref(false)
const connected = ref(false)
const error = ref('')
const draft = ref('')
const chatLog = ref(null)
const keyword = ref('')
const results = ref([])
const searching = ref(false)
const searched = ref(false)
const sameId = (a, b) => a != null && b != null && String(a) === String(b)
const isHost = computed(() => sameId(room.value?.hostId, session?.userId))
const currentSong = computed(() =>
    room.value?.queue.find((song) => sameId(song.id, room.value.songId))
)
const queueIds = computed(() => new Set((room.value?.queue ?? []).map((song) => String(song.id))))
const coverFor = (song) => song.cover || '/api/songs/' + song.id + '/cover'
const memberLabel = (id) => (sameId(id, session?.userId) ? '我' : '用户 ' + id)
const messageTime = (time) =>
    new Date(time).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })

let socket
let request
let retryTimer
let heartbeat
let retryDelay = 1000
let lastMessageAt = 0
let pingSentAt = 0
let clockOffset = 0
let sampledClock = false

const wallNow = () => performance.timeOrigin + performance.now()
const serverNow = () => wallNow() + clockOffset
const errorMessage = (cause) => cause?.response?.data?.message || cause?.message || '房间请求失败'

function applySnapshot(snapshot) {
    if (!acceptsRoomSnapshot(room.value, snapshot)) return
    room.value = { ...snapshot, messages: snapshot.messages ?? [] }
    syncAudio()
}

function syncAudio(force = false) {
    const snapshot = room.value
    if (!snapshot) return
    roomPlayback.value = {
        snapshot,
        song: currentSong.value,
        force: force === true,
        connected: connected.value,
        isHost: isHost.value,
        position: () => roomPosition(snapshot, serverNow()),
        play: startSong,
        toggle: toggleRoomPlayback,
        seek: seekRoomPlayback,
        step: stepRoomPlayback
    }
}

function send(command) {
    if (socket?.readyState !== WebSocket.OPEN) return false
    socket.send(JSON.stringify(command))
    return true
}

function startSong(song) {
    if (isHost.value && queueIds.value.has(String(song.id))) {
        send({ type: 'PLAYBACK', songId: song.id, playing: true, position: 0 })
    }
}

function toggleRoomPlayback() {
    if (!isHost.value || !currentSong.value) return
    send({
        type: 'PLAYBACK',
        songId: currentSong.value.id,
        playing: !room.value.playing,
        position:
            !room.value.playing &&
            player.duration > 0 &&
            player.currentTime >= player.duration - 0.25
                ? 0
                : localPlayhead()
    })
}

function localPlayhead() {
    const local = sameId(player.song.id, room.value.songId)
    const position =
        local && player.duration > 0 && (!room.value.playing || player.isPlaying)
            ? player.currentTime
            : roomPosition(room.value, serverNow())
    return player.duration > 0 && local ? Math.min(position, player.duration) : position
}

function seekRoomPlayback(position, play) {
    if (!isHost.value || !currentSong.value || !Number.isFinite(position)) return
    send({
        type: 'PLAYBACK',
        songId: currentSong.value.id,
        playing: play || room.value.playing,
        position
    })
}

function stepRoomPlayback(direction, ended = false) {
    if (!isHost.value || !room.value) return
    const song = nextRoomSong(room.value, direction)
    if (song) startSong(song)
    else if (ended && currentSong.value) {
        send({ type: 'PLAYBACK', songId: currentSong.value.id, playing: false, position: 0 })
    }
}

function ping() {
    pingSentAt = wallNow()
    send({ type: 'PING' })
}

function readMessage(raw) {
    let payload
    try {
        payload = JSON.parse(raw)
    } catch {
        return
    }
    if (!payload || typeof payload !== 'object') return
    lastMessageAt = wallNow()
    if (payload.error)
        error.value = typeof payload.error === 'string' ? payload.error : '房间操作失败'
    const snapshot = payload.snapshot ?? payload
    if (payload.type === 'PONG' || snapshot.code) {
        const serverTime = Number(payload.serverTime ?? snapshot.serverTime)
        if (Number.isFinite(serverTime) && serverTime > 0) {
            if (payload.type === 'PONG' && pingSentAt) {
                clockOffset = roomClockOffset(serverTime, pingSentAt, lastMessageAt) ?? clockOffset
                pingSentAt = 0
                sampledClock = true
                syncAudio()
            } else if (!sampledClock) {
                clockOffset = serverTime - lastMessageAt
            }
        }
    }
    applySnapshot(snapshot)
}

async function connect(signal, rejoin = false) {
    if (signal.aborted || !room.value || !sameSession(session, currentSession())) return
    const code = room.value.code
    try {
        if (rejoin) {
            const snapshot = await joinRoom(code, session, signal)
            if (signal.aborted) return
            applySnapshot(snapshot)
        }
        const { ticket } = await getRoomTicket(code, session, signal)
        if (signal.aborted) return
        const location = new URL('/ws/rooms', window.location.href)
        location.protocol = location.protocol === 'https:' ? 'wss:' : 'ws:'
        location.searchParams.set('ticket', ticket)
        const connection = new WebSocket(location)
        socket = connection
        connection.onopen = () => {
            if (socket !== connection) return
            connected.value = true
            syncAudio()
            retryDelay = 1000
            lastMessageAt = wallNow()
            ping()
            heartbeat = setInterval(() => {
                if (wallNow() - lastMessageAt > 25000) connection.close()
                else ping()
            }, 10000)
        }
        connection.onmessage = (event) => {
            if (socket === connection) readMessage(event.data)
        }
        connection.onclose = () => {
            if (socket !== connection) return
            socket = null
            connected.value = false
            syncAudio()
            clearInterval(heartbeat)
            reconnect(signal)
        }
    } catch (cause) {
        if (signal.aborted) return
        const status = cause?.response?.status
        if (!cause?.isAxiosError || (status >= 400 && status < 500 && status !== 429)) {
            stopRoom()
            error.value = errorMessage(cause)
        } else {
            reconnect(signal)
        }
    }
}

function reconnect(signal) {
    if (signal.aborted) return
    retryTimer = setTimeout(() => connect(signal, true), retryDelay)
    retryDelay = Math.min(retryDelay * 2, 15000)
}

function stopRoom(leave = false) {
    request?.abort()
    request = null
    clearInterval(heartbeat)
    clearTimeout(retryTimer)
    if (leave) send({ type: 'LEAVE' })
    const oldSocket = socket
    socket = null
    oldSocket?.close()
    room.value = null
    roomPlayback.value = null
    connected.value = false
    busy.value = false
    clockOffset = 0
    sampledClock = false
    pingSentAt = 0
    retryDelay = 1000
    keyword.value = ''
    results.value = []
    searched.value = false
    searching.value = false
    draft.value = ''
}

async function enterRoom(input = '') {
    const code = input.trim()
    if (input && !code) return
    stopRoom(true)
    request = new AbortController()
    const { signal } = request
    busy.value = true
    error.value = ''
    try {
        const snapshot = code
            ? await joinRoom(code, session, signal)
            : await createRoom(session, signal)
        if (signal.aborted) return
        applySnapshot(snapshot)
        if (!room.value) throw new Error('未能读取房间状态')
        if (route.query.code !== snapshot.code) {
            await router.replace({ name: 'ListeningRoom', query: { code: snapshot.code } })
        }
        connect(signal)
    } catch (cause) {
        if (!signal.aborted) error.value = errorMessage(cause)
    } finally {
        if (!signal.aborted) busy.value = false
    }
}

function leaveRoom() {
    stopRoom(true)
    error.value = ''
    inviteCode.value = ''
    router.replace({ name: 'ListeningRoom' })
}

async function copyInvite() {
    const href = router.resolve({ name: 'ListeningRoom', query: { code: room.value.code } }).href
    const url = new URL(href, window.location.href).href
    try {
        await navigator.clipboard.writeText(url)
        ElMessage.success('邀请链接已复制')
    } catch {
        ElMessage.info('可复制地址栏链接，或分享页面上的邀请码')
    }
}

async function findSongs() {
    if (!keyword.value || searching.value) return
    const { signal } = request
    searching.value = true
    try {
        const songs = await searchSongs(keyword.value)
        if (signal.aborted) return
        results.value = songs.slice(0, 12)
        searched.value = true
    } catch (cause) {
        if (!signal.aborted) error.value = errorMessage(cause)
    } finally {
        if (!signal.aborted) searching.value = false
    }
}

function sendMessage() {
    const text = draft.value.trim()
    if (text && send({ type: 'CHAT', text })) draft.value = ''
}

watch(
    () => room.value?.messages.at(-1),
    async (last, prior) => {
        if (!last || (last.sentAt === prior?.sentAt && last.text === prior?.text)) return
        await nextTick()
        if (chatLog.value) chatLog.value.scrollTop = chatLog.value.scrollHeight
    }
)

watch(
    () => route.query.code,
    (code) => {
        if (
            route.name !== 'ListeningRoom' ||
            typeof code !== 'string' ||
            !code.trim() ||
            code === room.value?.code
        )
            return
        inviteCode.value = code
        enterRoom(code)
    },
    { immediate: true }
)

onBeforeUnmount(() => stopRoom(true))
</script>

<style scoped>
.listening-room {
    display: grid;
    gap: 20px;
    max-width: 1080px;
    margin: 0 auto;
    padding: 28px 24px 110px;
}
.room-heading,
.now-playing,
.song-row {
    display: flex;
    align-items: center;
    gap: 12px;
}
.room-heading {
    justify-content: space-between;
    flex-wrap: wrap;
}
h1,
h2,
p {
    margin: 0;
}
h1 {
    font-size: 28px;
}
h2 {
    font-size: 17px;
}
p {
    margin-top: 6px;
    color: var(--el-text-color-secondary);
}
.room-actions,
.join-form,
.search-form,
.chat-form {
    display: flex;
    align-items: center;
    gap: 8px;
}
.room-actions :deep(.el-button + .el-button) {
    margin-left: 0;
}
.room-entry :deep(.el-card__body) {
    display: flex;
    flex-wrap: wrap;
    gap: 14px;
}
.now-playing {
    border: 1px solid var(--el-border-color-light);
    border-radius: 12px;
    padding: 16px;
    flex-wrap: wrap;
}
.now-playing img {
    width: 52px;
    height: 52px;
    object-fit: cover;
    border-radius: 6px;
}
.song-heading {
    flex: 1;
    min-width: 130px;
}
.room-grid {
    display: grid;
    grid-template-columns: minmax(0, 3fr) minmax(0, 2fr);
    gap: 18px;
    align-items: start;
}
.room-sidebar {
    display: grid;
    gap: 18px;
}
.song-list,
.member-list {
    margin: 0;
    padding: 0;
    list-style: none;
}
.song-row {
    min-height: 48px;
    border-bottom: 1px solid var(--el-border-color-lighter);
}
.song-row :deep(.el-button + .el-button) {
    margin-left: 0;
}
.song-label {
    display: grid;
    gap: 3px;
    flex: 1;
    min-width: 0;
}
.song-label > * {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
}
.song-label span,
.muted {
    font-size: 13px;
    color: var(--el-text-color-secondary);
}
.search-form,
.chat-form {
    margin-top: 14px;
}
.search-results {
    margin-top: 8px;
}
.member-list li {
    display: flex;
    align-items: center;
    flex-wrap: wrap;
    gap: 6px;
    padding: 4px 0;
}
.chat-log {
    max-height: 300px;
    overflow: auto;
}
.chat-message {
    margin-bottom: 12px;
    overflow-wrap: anywhere;
}
.chat-message div {
    font-size: 12px;
    color: var(--el-text-color-secondary);
}
.chat-message p {
    color: var(--el-text-color-primary);
    margin-top: 3px;
}
@media (max-width: 820px) {
    .room-grid {
        grid-template-columns: minmax(0, 1fr);
    }
    .listening-room {
        padding-inline: 14px;
    }
}
</style>

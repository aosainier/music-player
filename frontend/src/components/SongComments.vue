<template>
    <Transition name="comments-rise">
        <section
            v-if="visible"
            class="comments-panel"
            :class="{ 'comments-embedded': embedded }"
            aria-label="歌曲评论"
            @keydown.esc="$emit('close')"
        >
            <header v-if="embedded" class="embedded-header">
                <button class="embedded-back" @click="$emit('close')">← 返回</button>
                <div class="embedded-song">
                    <img :src="song.cover" alt="" />
                    <div>
                        <h2>{{ song.name }}</h2>
                        <p>专辑：{{ song.album || '未知专辑' }}　歌手：{{ song.artist }}</p>
                    </div>
                </div>
            </header>
            <header v-else>
                <button class="back" @click="$emit('close')" aria-label="收起评论">⌄</button>
                <button
                    type="button"
                    class="song-pill"
                    @click="$emit('close')"
                    title="返回歌词"
                    aria-label="返回当前歌曲歌词"
                >
                    <img :src="song.cover" alt="" />
                    <span class="song-pill-text"
                        ><strong>{{ song.name }}</strong
                        ><span class="song-pill-artist"> — {{ song.artist }}</span></span
                    >
                    <svg
                        class="song-pill-arrow"
                        width="18"
                        height="18"
                        viewBox="0 0 24 24"
                        fill="none"
                        stroke="currentColor"
                        stroke-width="1.8"
                        stroke-linecap="round"
                        stroke-linejoin="round"
                        aria-hidden="true"
                    >
                        <path d="m6 15 6-6 6 6" />
                    </svg>
                </button>
            </header>
            <div ref="scrollArea" class="comment-scroll">
                <div class="section-title">
                    <h2>
                        全部评论 <small>{{ total }}</small>
                    </h2>
                    <span>最新</span>
                </div>
                <div v-if="embedded" class="inline-composer">
                    <div v-if="target" class="inline-reply">
                        回复 {{ target.nickname }} <button @click="target = null">取消</button>
                    </div>
                    <textarea
                        ref="inlineInput"
                        v-model="draft"
                        maxlength="1000"
                        placeholder="说点什么吧…"
                        :disabled="sending"
                        @keydown.ctrl.enter.prevent="publish"
                    ></textarea>
                    <div class="inline-toolbar">
                        <small>{{ 1000 - draft.length }}</small
                        ><button :disabled="sending || !draft.trim() || loading" @click="publish">
                            {{ sending ? '发布中…' : '发布' }}
                        </button>
                    </div>
                </div>
                <div v-if="error" class="empty">
                    {{ error }} <button @click="load()">重新加载</button>
                </div>
                <div v-else-if="loading && !items.length" class="empty">正在加载评论…</div>
                <div v-else-if="!items.length" class="empty">
                    还没有评论，来写下这首歌带给你的感受吧。
                </div>
                <article v-for="item in items" :key="item.id" class="comment-row">
                    <UserAvatar :src="commentAvatar(item)" :size="48" />
                    <div class="comment-body">
                        <div class="nickname">
                            {{ item.nickname }} <small v-if="item.demo">示例</small>
                        </div>
                        <p>{{ item.content }}</p>
                        <div class="meta">
                            <time>{{ formatDate(item.createdAt) }}</time>
                            <div>
                                <button
                                    :class="{ liked: Number(item.liked) }"
                                    :disabled="item.busy"
                                    @click="like(item)"
                                >
                                    ♡ {{ item.likeCount || '' }}</button
                                ><button @click="replyTo(item)">回复</button>
                                <button v-if="!item.demo && item.id" @click="reportDialog?.open('COMMENT', item.id)">
                                    举报
                                </button>
                                <button
                                    v-if="Number(item.userId) === viewerId"
                                    @click="remove(item)"
                                >
                                    删除
                                </button>
                            </div>
                        </div>
                        <button
                            v-if="item.replyCount && !item.demo"
                            class="reply-toggle"
                            @click="showReplies(item)"
                        >
                            {{ item.expanded ? '收起回复' : `查看 ${item.replyCount} 条回复` }}
                        </button>
                        <div v-if="item.expanded" class="replies">
                            <div v-for="reply in item.replies" :key="reply.id" class="reply">
                                <span class="nickname">{{ reply.nickname }}</span>
                                <p>{{ reply.content }}</p>
                                <div class="meta">
                                    <time>{{ formatDate(reply.createdAt) }}</time
                                    ><button
                                        :class="{ liked: Number(reply.liked) }"
                                        :disabled="reply.busy"
                                        @click="like(reply)"
                                    >
                                        ♡ {{ reply.likeCount || '' }}
                                    </button>
                                    <button v-if="reply.id" @click="reportDialog?.open('COMMENT', reply.id)">
                                        举报
                                    </button>
                                    <button
                                        v-if="Number(reply.userId) === viewerId"
                                        @click="remove(reply, item)"
                                    >
                                        删除
                                    </button>
                                </div>
                            </div>
                            <button v-if="item.replyMore" @click="showReplies(item, true)">
                                更多回复
                            </button>
                        </div>
                    </div>
                </article>
                <button v-if="more" class="load-more" :disabled="loading" @click="load(true)">
                    {{ loading ? '加载中…' : '加载更多评论' }}
                </button>
                <details v-if="!loading && !error" class="demo-section" :open="items.length === 0">
                    <summary>示例评论 · 仅展示界面，不计入真实评论</summary>
                    <article v-for="(text, i) in demos" :key="i" class="comment-row">
                        <div class="avatar initials">{{ ['听', '风', '月'][i] }}</div>
                        <div class="comment-body">
                            <div class="nickname">
                                {{ ['听歌的人', '晚风来信', '月亮收藏家'][i] }} <small>示例</small>
                            </div>
                            <p>{{ text }}</p>
                            <div class="meta">示例内容</div>
                        </div>
                    </article>
                </details>
            </div>
            <footer v-if="!embedded">
                <button
                    class="open-composer"
                    :disabled="sending || loading || !song.id"
                    @click="openComposer"
                >
                    ✎ 发表评论
                </button>
            </footer>
        </section>
    </Transition>
    <el-dialog
        v-model="composerOpen"
        class="comment-composer"
        modal-class="comment-composer-overlay"
        width="min(520px, calc(100vw - 32px))"
        align-center
        append-to-body
        :z-index="11000"
        :close-on-click-modal="false"
        :close-on-press-escape="!sending"
        :before-close="closeComposer"
        @opened="input?.focus()"
    >
        <template #header
            ><h3 class="composer-title" :title="song.name">歌曲：{{ song.name }}</h3></template
        >
        <div v-if="target" class="composer-reply">回复 {{ target.nickname }}</div>
        <div class="composer-field">
            <textarea
                ref="input"
                v-model="draft"
                maxlength="1000"
                placeholder="说点什么吧…"
                :disabled="sending"
                @keydown.ctrl.enter.prevent="publish"
            ></textarea>
            <div class="composer-count">{{ 1000 - draft.length }}</div>
        </div>
        <div class="composer-submit-row">
            <el-button
                class="composer-submit"
                :loading="sending"
                :disabled="!draft.trim() || sending"
                @click="publish"
                >{{ sending ? '发布中…' : '发布' }}</el-button
            >
        </div>
    </el-dialog>
    <ContentReportDialog ref="reportDialog" />
</template>
<script setup>
import { ref, watch, nextTick } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '../api/request'
import { setCommentCount } from '../utils/commentCounts'
import UserAvatar from './UserAvatar.vue'
import ContentReportDialog from './ContentReportDialog.vue'
import { currentProfile } from '../utils/userProfile'
function commentAvatar(item) {
    const own = localStorage.getItem('current_user_id')
    return own && String(item.userId) === String(own) && currentProfile.value
        ? currentProfile.value.avatar || ''
        : item.avatar || ''
}
const props = defineProps({
    visible: Boolean,
    embedded: Boolean,
    song: { type: Object, default: () => ({}) }
})
const emit = defineEmits(['close', 'count'])
const items = ref([]),
    total = ref(0),
    viewerId = ref(-1),
    loading = ref(false),
    error = ref(''),
    more = ref(false),
    draft = ref(''),
    target = ref(null),
    sending = ref(false),
    input = ref(null),
    scrollArea = ref(null)
const composerOpen = ref(false)
const reportDialog = ref(null)
const inlineInput = ref(null)
const drafts = new Map()
let generation = 0
const demos = [
    '前奏响起的那一刻，今天的疲惫好像都轻了一点。',
    '有些歌适合分享，有些歌适合一个人戴着耳机慢慢听。',
    '把喜欢的旋律收藏起来，等下一次晚风经过。'
]
const url = (id = props.song.id) => `/songs/${encodeURIComponent(id)}/comments`
const formatDate = (value) => (value ? String(value).replace('T', ' ').slice(0, 16) : '')
async function call(method, path, data) {
    const response = await request({
        method,
        url: path,
        ...(method === 'get' ? { params: data } : { data })
    })
    if (!response.data?.success) throw new Error(response.data?.message || '操作失败')
    return response.data.data
}
async function load(append = false) {
    const id = props.song.id,
        version = generation
    if (!id) {
        error.value = '这首歌曲尚未入库，暂不支持评论'
        return
    }
    loading.value = true
    error.value = ''
    try {
        const data = await call('get', url(id), { before: append ? items.value.at(-1)?.id : 0 })
        if (version !== generation) return
        items.value = append ? [...items.value, ...data.items] : data.items
        total.value = data.total
        setCommentCount(id, data.total)
        viewerId.value = Number(data.viewerId)
        more.value = data.hasMore
        emit('count', total.value)
    } catch (e) {
        if (version === generation) error.value = e.message
    } finally {
        if (version === generation) loading.value = false
    }
}
watch(
    () => [props.visible, props.song.id],
    async ([visible, id], old) => {
        composerOpen.value = false
        generation++
        if (old?.[1]) drafts.set(old[1], draft.value)
        draft.value = drafts.get(id) || ''
        target.value = null
        items.value = []
        total.value = 0
        more.value = false
        error.value = ''
        if (visible) {
            await load()
            await nextTick()
            scrollArea.value?.scrollTo(0, 0)
        }
    },
    { immediate: true }
)
function auth() {
    if (!localStorage.getItem('token')) {
        ElMessage.warning('请先登录后参与评论')
        return false
    }
    return true
}
function openComposer() {
    if (!auth()) return
    target.value = null
    composerOpen.value = true
}
function closeComposer(done) {
    if (!sending.value) done()
}
function replyTo(item) {
    if (!auth()) return
    target.value = item
    if (props.embedded) {
        nextTick(() => {
            inlineInput.value?.scrollIntoView({ behavior: 'smooth', block: 'center' })
            inlineInput.value?.focus()
        })
        return
    }
    composerOpen.value = true
    nextTick(() => input.value?.focus())
}
async function publish() {
    if (sending.value || !draft.value.trim() || !auth()) return
    const version = generation,
        id = props.song.id,
        content = draft.value,
        parentId = target.value?.id
    sending.value = true
    try {
        await call('post', url(id), { content, parentId })
        drafts.delete(id)
        if (version !== generation) return
        composerOpen.value = false
        draft.value = ''
        target.value = null
        await load()
        ElMessage.success('评论已发布')
    } catch (e) {
        ElMessage.error(e.message)
    } finally {
        sending.value = false
    }
}
async function like(item) {
    if (item.busy || !auth()) return
    const liked = !Number(item.liked),
        id = props.song.id
    item.busy = true
    try {
        await call('put', `${url(id)}/${item.id}/like`, { liked })
        item.liked = liked ? 1 : 0
        item.likeCount = Number(item.likeCount) + (liked ? 1 : -1)
    } catch (e) {
        ElMessage.error(e.message)
    } finally {
        item.busy = false
    }
}
async function showReplies(item, append = false) {
    if (item.expanded && !append) {
        item.expanded = false
        return
    }
    const version = generation
    try {
        const data = await call('get', url(), {
            parentId: item.id,
            before: append ? item.replies?.at(-1)?.id : 0
        })
        if (version !== generation) return
        item.replies = append ? [...item.replies, ...data.items] : data.items
        item.replyMore = data.hasMore
        item.expanded = true
    } catch (e) {
        ElMessage.error(e.message)
    }
}
async function remove(item, parent) {
    if (item.deleting) return
    item.deleting = true
    const id = props.song.id,
        version = generation
    try {
        await ElMessageBox.confirm(
            item.parentId
                ? '确定删除这条回复吗？'
                : '确定删除这条评论吗？该评论下的回复也将不再显示。',
            '删除评论'
        )
        await call('delete', `${url(id)}/${item.id}`)
        if (version !== generation) return
        if (parent) {
            parent.replies = (parent.replies || []).filter((reply) => reply.id !== item.id)
            parent.replyCount = Math.max(0, Number(parent.replyCount) - 1)
        } else {
            items.value = items.value.filter((comment) => comment.id !== item.id)
        }
        if (target.value?.id === item.id) target.value = null
        await load()
        ElMessage.success('已删除')
    } catch (e) {
        if (e instanceof Error) ElMessage.error(e.message)
    } finally {
        item.deleting = false
    }
}
</script>
<style scoped>
.comments-panel {
    position: absolute;
    inset: 0 0 90px;
    z-index: 20;
    display: flex;
    flex-direction: column;
    background: linear-gradient(155deg, #484949, #373838 65%, #303131);
    color: #eee;
    will-change: transform;
}
.comments-panel button {
    background: transparent;
    border: 0;
    color: #aaa;
    cursor: pointer;
    font: inherit;
}
.comments-panel button:hover {
    color: #fff;
}
.comments-panel button:disabled {
    opacity: 0.4;
    cursor: default;
}
header {
    position: relative;
    display: flex;
    align-items: center;
    justify-content: center;
    padding: 24px 4%;
    gap: 16px;
}
.back {
    position: absolute;
    left: 4%;
    font-size: 32px !important;
}
.song-pill {
    display: flex;
    align-items: center;
    gap: 14px;
    border: 1px solid #ffffff12 !important;
    background: #ffffff04 !important;
    color: #ededed !important;
    border-radius: 50px;
    padding: 8px 25px 8px 8px;
    max-width: 70%;
    transition:
        background 0.2s,
        border-color 0.2s;
}
.song-pill img {
    width: 46px;
    height: 46px;
    object-fit: cover;
    border-radius: 50%;
}
.song-pill:hover {
    background: #ffffff0d !important;
    border-color: #ffffff25 !important;
}
.song-pill:focus-visible {
    outline: 2px solid #bcc9d6;
    outline-offset: 4px;
}
.song-pill-text {
    min-width: 0;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
    text-align: left;
}
.song-pill-text strong {
    color: #eee;
}
.song-pill-artist {
    color: #b4b4b4;
}
.song-pill-arrow {
    flex-shrink: 0;
    margin-left: 10px;
    color: #b8b8b8;
}
.song-pill img {
    flex-shrink: 0;
}
.comment-scroll {
    overflow: auto;
    flex: 1;
    min-height: 0;
    padding: 0 7% 24px;
    scrollbar-width: thin;
    scrollbar-color: #484848 transparent;
}
.section-title {
    display: flex;
    align-items: center;
    justify-content: space-between;
}
.section-title h2 {
    font-size: 22px;
}
.section-title small {
    font-size: 13px;
    color: #aaa;
    vertical-align: super;
    margin-left: 6px;
}
.section-title > span {
    font-size: 13px;
    color: #999;
}
.comment-row {
    display: flex;
    gap: 18px;
    padding: 25px 0;
    border-bottom: 1px solid #ffffff0c;
}
.avatar {
    width: 48px;
    height: 44px;
    border-radius: 50%;
    object-fit: cover;
    flex-shrink: 0;
}
.initials {
    display: grid;
    place-items: center;
    background: linear-gradient(135deg, #535e60, #353d43);
    color: #d7e1e5;
    font-size: 20px;
}
.comment-body {
    flex: 1;
    min-width: 0;
}
.nickname {
    color: #8da5c3;
    font-size: 15px;
}
.nickname small {
    color: #999;
    background: #ffffff0a;
    font-size: 11px;
    padding: 2px 6px;
    border-radius: 4px;
    margin-left: 6px;
}
p {
    white-space: pre-wrap;
    overflow-wrap: anywhere;
    line-height: 1.8;
    margin: 8px 0 14px;
    font-size: 16px;
}
.meta {
    display: flex;
    align-items: center;
    justify-content: space-between;
    color: #aaa;
    font-size: 12px;
    gap: 12px;
}
.meta button {
    margin-left: 18px;
}
.liked {
    color: #ed7777 !important;
}
.reply-toggle {
    margin-top: 16px;
    font-size: 13px !important;
    color: #8da5c3 !important;
}
.replies {
    background: #ffffff03;
    padding: 0 18px;
    margin-top: 12px;
    border-radius: 10px;
}
.reply {
    padding: 18px 0;
    border-bottom: 1px solid #ffffff08;
}
.reply p {
    font-size: 14px;
}
.empty {
    padding: 60px 0;
    text-align: center;
    color: #999;
}
.load-more {
    display: block;
    margin: 25px auto;
}
.demo-section {
    margin-top: 25px;
    color: #b2b2b2;
}
.demo-section summary {
    font-size: 12px;
    cursor: pointer;
}
footer {
    padding: 12px 7% 20px;
    text-align: center;
    background: transparent;
    border-top: 0;
}
.open-composer {
    background: #ffffff20 !important;
    border: 1px solid #ffffff18 !important;
    color: #f4f4f4 !important;
    border-radius: 28px;
    padding: 11px 34px;
    font-size: 17px !important;
}
.open-composer:hover {
    background: #ffffff30 !important;
}
:global(.comment-composer-overlay) {
    background: transparent !important;
    backdrop-filter: none !important;
}
:global(.comment-composer) {
    border-radius: 18px !important;
    padding: 22px 26px 26px !important;
    background: #fff !important;
    --el-text-color-primary: #293348;
    --el-color-primary: #ff3759;
}
.composer-title {
    margin: 6px 24px 16px 0;
    color: #293348;
    font-size: 20px;
    font-weight: 600;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
}
.composer-reply {
    margin: -8px 0 15px;
    color: #75839a;
    font-size: 13px;
}
.composer-field {
    background: #f7f8fa;
    border: 1px solid #e8ebef;
    border-radius: 13px;
    padding: 20px;
}
.composer-field:focus-within {
    border-color: #b5bfce;
}
.composer-field textarea {
    display: block;
    width: 100%;
    min-height: 115px;
    box-sizing: border-box;
    resize: vertical;
    border: 0;
    background: transparent;
    outline: none;
    font: inherit;
    font-size: 16px;
    color: #303b4f;
    line-height: 1.7;
}
.composer-field textarea::placeholder {
    color: #9ca5b4;
}
.composer-count {
    color: #9ca5b4;
    font-size: 12px;
    text-align: right;
    padding-top: 18px;
}
.composer-submit-row {
    text-align: center;
    padding-top: 20px;
}
.composer-submit {
    width: 190px;
    height: 44px;
    border-radius: 28px;
    background: #ff3759;
    border: 0;
    color: white;
    font-size: 17px;
}
.composer-submit:hover {
    background: #ed2c4e;
    color: white;
}
.composer-submit.is-disabled {
    background: #ffc1cb;
    color: white;
}
.comments-rise-enter-active,
.comments-rise-leave-active {
    transition: transform 450ms cubic-bezier(0.4, 0, 0.2, 1);
}
.comments-rise-enter-from,
.comments-rise-leave-to {
    transform: translateY(100%);
}
@media (max-width: 650px) {
    header {
        padding: 15px;
    }
    .song-pill-artist {
        display: none;
    }
    .comment-scroll {
        padding: 0 20px;
    }
    .comment-row {
        gap: 12px;
    }
    .avatar {
        width: 36px;
        height: 36px;
    }
    footer {
        padding: 12px 20px;
    }
    .publish {
        padding: 10px !important;
    }
    .meta button {
        margin-left: 8px;
    }
}
@media (prefers-reduced-motion: reduce) {
    .comments-rise-enter-active,
    .comments-rise-leave-active {
        transition: none;
    }
}
/* 主界面评论页与歌词页共用数据逻辑，视觉和编辑器按入口区分。 */
.comments-embedded {
    position: relative;
    inset: auto;
    min-height: 100%;
    background: #f7f9fc;
    color: #344258;
    z-index: auto;
}
.comments-embedded .comment-scroll {
    overflow: visible;
    padding: 0 40px 45px;
}
.comments-embedded .embedded-header {
    display: block;
    padding: 24px 40px 10px;
}
.embedded-back {
    margin-bottom: 22px;
    color: #7c889a !important;
    font-size: 13px !important;
}
.embedded-song {
    display: flex;
    align-items: center;
    gap: 18px;
    margin-bottom: 18px;
}
.embedded-song img {
    width: 72px;
    height: 72px;
    border-radius: 9px;
    object-fit: cover;
}
.embedded-song h2 {
    font-size: 20px;
    margin: 0 0 12px;
    color: #334056;
}
.embedded-song p {
    margin: 0;
    color: #8c97a8;
    font-size: 12px;
}
.inline-composer {
    background: #f0f3f7;
    border: 1px solid #e2e7ee;
    border-radius: 11px;
    padding: 16px 20px 12px;
    margin: 4px 0 30px;
}
.inline-composer textarea {
    width: 100%;
    box-sizing: border-box;
    min-height: 65px;
    resize: vertical;
    border: 0;
    outline: none;
    background: transparent;
    color: #44516a;
    font: inherit;
    font-size: 14px;
    line-height: 1.8;
}
.inline-composer textarea::placeholder {
    color: #a0aaba;
}
.inline-toolbar {
    display: flex;
    align-items: center;
    justify-content: space-between;
    color: #a0aaba;
}
.comments-embedded .inline-toolbar button {
    color: #ee5269;
    padding: 4px 10px;
}
.inline-reply {
    font-size: 12px;
    color: #73849e;
    margin-bottom: 8px;
}
.comments-embedded .comment-row {
    border-bottom-color: #e6ebf1;
}
.comments-embedded .meta {
    color: #9aa5b5;
}
.comments-embedded button {
    color: #8190a6;
}
.comments-embedded button:hover {
    color: #e5536a;
}
.comments-embedded .empty {
    color: #99a5b5;
    padding: 35px 0;
}
.comments-embedded .replies {
    background: #eef2f7;
}
.comments-embedded .demo-section {
    color: #9aa5b5;
}
.comments-embedded .section-title h2 {
    font-size: 19px;
}
@media (max-width: 700px) {
    .comments-embedded .comment-scroll {
        padding: 0 20px 30px;
    }
    .comments-embedded .embedded-header {
        padding: 20px;
    }
}
</style>

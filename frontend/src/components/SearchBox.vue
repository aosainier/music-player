<template>
    <el-popover
        v-model:visible="opened"
        trigger="click"
        placement="bottom-start"
        :width="520"
        :show-arrow="false"
        popper-class="music-search-popover"
    >
        <template #reference
            ><div class="music-search">
                <el-input
                    v-model="keyword"
                    placeholder="搜索歌曲、歌手…"
                    maxlength="100"
                    clearable
                    @focus="openHistory"
                    @keydown.enter.prevent="submit(keyword)"
                    @keydown.esc="opened = false"
                    ><template #prefix
                        ><button
                            class="search-icon"
                            @click.stop="submit(keyword)"
                            aria-label="搜索"
                        >
                            <Search /></button></template
                ></el-input></div
        ></template>
        <div class="history-title">
            <strong>搜索历史</strong
            ><button v-if="history.length" title="清空搜索历史" @click="clearHistory">
                <Delete />
            </button>
        </div>
        <div v-if="history.length" class="history-tags">
            <div v-for="term in history" :key="term" class="history-tag">
                <button class="history-term" @click="submit(term)" :title="term">{{ term }}</button
                ><button
                    class="remove-term"
                    @click="remove(term)"
                    :aria-label="'删除搜索记录 ' + term"
                >
                    ×
                </button>
            </div>
        </div>
        <p v-else class="history-empty">暂无搜索记录，输入歌名或歌手开始搜索。</p>
    </el-popover>
</template>
<script setup>
import { ref, watch } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { Search, Delete } from '@element-plus/icons-vue'
const router = useRouter(),
    route = useRoute()
const keyword = ref(''),
    opened = ref(false),
    history = ref([])
const key = () => `search-history:${localStorage.getItem('current_user_id') || 'guest'}`
function openHistory() {
    try {
        const data = JSON.parse(localStorage.getItem(key()) || '[]')
        history.value = Array.isArray(data)
            ? data.filter((value) => typeof value === 'string').slice(0, 20)
            : []
    } catch {
        history.value = []
    }
    opened.value = true
}
function save() {
    try {
        localStorage.setItem(key(), JSON.stringify(history.value))
    } catch {}
}
function submit(value) {
    const term = value.trim().slice(0, 100)
    if (!term) {
        openHistory()
        return
    }
    keyword.value = term
    history.value = [term, ...history.value.filter((item) => item !== term)].slice(0, 20)
    save()
    opened.value = false
    router.push({ path: '/main/search', query: { q: term } })
}
function clearHistory() {
    history.value = []
    save()
}
function remove(term) {
    history.value = history.value.filter((item) => item !== term)
    save()
}
watch(
    () => route.fullPath,
    () => {
        opened.value = false
        if (route.path === '/main/search') keyword.value = String(route.query.q || '')
    },
    { immediate: true }
)
</script>
<style scoped>
.music-search {
    width: min(400px, 44vw);
}
.music-search :deep(.el-input__wrapper) {
    height: 39px;
    border-radius: 22px;
    box-shadow: 0 0 0 1px #dce2ea inset;
    background: #ffffffb3;
    padding: 0 15px;
}
.search-icon {
    display: flex;
    align-items: center;
    justify-content: center;
    background: none;
    border: 0;
    padding: 0 8px 0 0;
    cursor: pointer;
    color: #8a96a6;
}
.search-icon svg {
    width: 20px;
    height: 20px;
}
.history-title {
    display: flex;
    align-items: center;
    gap: 12px;
    color: #344258;
    font-size: 14px;
    padding: 4px 0 17px;
}
.history-title button {
    background: none;
    border: 0;
    color: #9ba5b2;
    cursor: pointer;
    display: flex;
    padding: 3px;
}
.history-title svg {
    width: 16px;
    height: 16px;
}
.history-tags {
    display: flex;
    flex-wrap: wrap;
    gap: 9px;
    max-height: 230px;
    overflow: auto;
}
.history-tag {
    display: flex;
    align-items: center;
    border: 1px solid #e6e9ee;
    background: #f3f5f8;
    border-radius: 20px;
    max-width: 210px;
}
.history-term {
    border: 0;
    background: none;
    padding: 7px 3px 7px 13px;
    font: inherit;
    font-size: 13px;
    color: #738096;
    overflow: hidden;
    white-space: nowrap;
    text-overflow: ellipsis;
    cursor: pointer;
}
.remove-term {
    background: none;
    border: 0;
    padding: 6px 9px;
    color: #a5aebc;
    cursor: pointer;
}
.history-tag:hover {
    background: #fcebef;
    border-color: #f6d4dd;
}
.history-empty {
    color: #9ca6b5;
    font-size: 13px;
    margin: 8px 0 12px;
}
:global(.music-search-popover) {
    box-sizing: border-box;
    border-radius: 12px !important;
    padding: 22px !important;
    max-width: calc(100vw - 32px);
    box-shadow: 0 8px 35px #26384b12 !important;
}
</style>

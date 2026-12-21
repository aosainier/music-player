<template>
    <div class="main-container" :class="{ 'has-player': hasPlayer }">
        <div
            class="library-background"
            aria-hidden="true"
            :style="{
                background: libraryBackground
                    ? 'linear-gradient(180deg, rgb(' + libraryBackground + ') 0%, #fff 85%)'
                    : '#fff'
            }"
        ></div>
        <!-- 左侧菜单 -->
        <LeftMenu />

        <!-- 右侧区域 -->
        <div class="main-right">
            <Header />

            <main class="main-content">
                <div v-show="!commentsVisible" class="route-page"><router-view /></div>
                <SongComments
                    embedded
                    :visible="commentsVisible"
                    :song="currentSong || {}"
                    @close="commentsVisible = false"
                />
            </main>
        </div>

        <!-- 底部播放器 -->
        <PlayerBar v-show="hasPlayer" @open-lyric="openLyric" @open-comments="openComments" />

        <!-- 歌词页面 -->
        <LyricPlayer :visible="showLyric" :song="activeSong" @close="closeLyric" />
    </div>
</template>

<script setup>
import { ref, watch, computed, provide } from 'vue'
import { player } from '../utils/player'
const hasPlayer = computed(() => Boolean(player.song.id != null || player.song.url))
import { useRoute } from 'vue-router'
import LeftMenu from '../components/LeftMenu.vue'
import Header from '../components/Header.vue'
import PlayerBar from '../components/PlayerBar.vue'
import LyricPlayer from '../components/LyricPlayer.vue'
import SongComments from '../components/SongComments.vue'

const libraryBackground = ref('')
provide('libraryBackground', libraryBackground)
const route = useRoute()
watch(
    () => route.path,
    () => {
        commentsVisible.value = false
    }
)
const showLyric = ref(false)
const commentsVisible = ref(false)
const currentSong = ref(null)
const activeSong = computed(() => (player.song.id != null || player.song.url ? player.song : currentSong.value))

const openLyric = (song) => {
    currentSong.value = song
    commentsVisible.value = false
    showLyric.value = true
}

const closeLyric = () => {
    showLyric.value = false
}

const openComments = (song) => {
    currentSong.value = song
    commentsVisible.value = true
}
</script>

<style scoped>
.has-player .main-right {
    padding-bottom: 85px;
}
.main-container:not(.has-player) :deep(.sidebar) {
    padding-bottom: 16px;
}

.main-container :deep(.sidebar) {
    background: transparent;
}
.main-right :deep(.header) {
    background: transparent;
    flex-shrink: 0;
}
.main-content {
    background: transparent;
}
.route-page {
    min-height: 100%;
    display: flex;
    flex-direction: column;
}
.route-page > :deep(*) {
    min-height: 100%;
    flex: 1;
    background: transparent !important;
}
.main-content :deep(.comments-embedded) {
    background: transparent;
}

.library-background {
    position: absolute;
    inset: 0;
    overflow: hidden;
    z-index: -1;
    pointer-events: none;
    background: #fff;
}
.main-container {
    position: relative;
    isolation: isolate;
    width: 100%;
    height: 100vh;
    display: flex;
    overflow: hidden;
    background: transparent;
    --main-surface: #fff;
    background: #fff;
}

.main-right {
    flex: 1;
    min-width: 0;
    height: 100vh;
    padding-bottom: 0;
    box-sizing: border-box;
    background: transparent;
    display: flex;
    flex-direction: column;
}

.main-content {
    flex: 1;
    min-height: 0;
    overflow-y: auto;
    padding-bottom: 0;
    box-sizing: border-box;
}

.main-content::-webkit-scrollbar {
    width: 6px;
}

.main-content::-webkit-scrollbar-thumb {
    background: #d8d8d8;
    border-radius: 10px;
}

.main-content::-webkit-scrollbar-track {
    background: transparent;
}

/* 评论面板挂载层：不挡页面与播放条交互，面板出现时自身恢复点击 */
.comments-layer {
    position: fixed;
    inset: 0;
    z-index: 9990;
    pointer-events: none;
}

.comments-layer :deep(.comments-panel) {
    pointer-events: auto;
}
</style>

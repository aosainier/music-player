<template>
    <ul class="theme-track-list">
        <li v-for="(item, index) in items" :key="item.song.id">
            <button
                class="theme-track"
                type="button"
                :aria-label="`播放 ${item.song.name}`"
                @click="$emit('play', item.song)"
            >
                <span class="track-number">{{ index + 1 }}</span>
                <img
                    :src="item.song.cover || COVER_FALLBACK"
                    loading="lazy"
                    alt=""
                    width="46"
                    height="46"
                    @error="handleCoverError"
                />
                <span class="track-info">
                    <strong :title="item.song.name">{{ item.song.name }}</strong>
                    <small>{{ item.song.artist || '未知歌手' }}</small>
                </span>
                <span v-if="item.reason" class="track-reason">{{ item.reason }}</span>
                <el-icon class="play-icon" aria-hidden="true"><VideoPlay /></el-icon>
            </button>
        </li>
    </ul>
</template>

<script setup>
import { VideoPlay } from '@element-plus/icons-vue'
import { COVER_FALLBACK, handleCoverError } from '../utils/cover'

defineProps({ items: { type: Array, required: true } })
defineEmits(['play'])
</script>

<style scoped>
.theme-track-list {
    margin: 0;
    padding: 0;
    list-style: none;
}
.theme-track {
    display: grid;
    grid-template-columns: 24px 46px minmax(120px, 1fr) minmax(0, 180px) 24px;
    width: 100%;
    align-items: center;
    gap: 12px;
    border: 0;
    background: transparent;
    padding: 10px 8px;
    border-bottom: 1px solid #edf0f3;
    color: #324155;
    text-align: left;
    cursor: pointer;
    border-radius: 7px;
}
.theme-track:hover,
.theme-track:focus-visible {
    background: #f8f1f3;
}
.track-number {
    color: #97a2af;
    text-align: center;
    font-size: 13px;
}
.theme-track img {
    border-radius: 8px;
    object-fit: cover;
}
.track-info {
    display: grid;
    gap: 5px;
    min-width: 0;
}
.track-info strong,
.track-info small,
.track-reason {
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
}
.track-info strong {
    font-size: 14px;
    font-weight: 600;
}
.track-info small,
.track-reason {
    color: #788493;
    font-size: 12px;
}
.play-icon {
    color: #e94860;
    font-size: 20px;
}
@media (max-width: 900px) {
    .theme-track {
        grid-template-columns: 24px 46px minmax(0, 1fr) 24px;
    }
    .track-reason {
        display: none;
    }
}
</style>

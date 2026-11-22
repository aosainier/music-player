<template>
    <button class="playback-mode" type="button" :title="label" :aria-label="label" @click="cycle">
        <svg
            viewBox="0 0 24 24"
            width="21"
            height="21"
            fill="none"
            stroke="currentColor"
            stroke-width="1.7"
            stroke-linecap="round"
            stroke-linejoin="round"
            aria-hidden="true"
        >
            <path v-if="player.mode === 'ordered'" d="M4 6h16M4 12h10m-10 6h10m3-2 4 2-4 2z" />
            <path
                v-else-if="player.mode === 'shuffle'"
                d="M3 6h3c5 0 6 12 12 12h3m-3-3 3 3-3 3M3 18h3c2 0 3-2 4-4m4-4c1-2 2-4 4-4h3m-3-3 3 3-3 3"
            />
            <path
                v-else-if="player.mode === 'heart'"
                d="M12 20 4 12a5 5 0 0 1 8-6 5 5 0 0 1 8 6zM5 12h4l2-3 2 5 2-2h4"
            />
            <path
                v-else
                d="M20 8a4 4 0 0 0-4-4H7l2-2M7 4l2 2M4 16a4 4 0 0 0 4 4h9l-2 2m2-2-2-2M11 10l1-1v6"
            />
        </svg>
    </button>
</template>

<script setup>
import { computed } from 'vue'
import { playbackModes, player } from '../utils/player'

const index = computed(() => playbackModes.findIndex((mode) => mode.id === player.mode))
const label = computed(() => '播放模式 · ' + playbackModes[index.value].label)
function cycle() {
    player.mode = playbackModes[(index.value + 1) % playbackModes.length].id
}
</script>

<style scoped>
button.playback-mode {
    display: grid;
    place-items: center;
    width: 30px;
    height: 32px;
    padding: 0;
    border: 0;
    background: transparent;
    color: inherit;
    cursor: pointer;
}
</style>

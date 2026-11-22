<template>
    <svg width="24" height="24" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
        <template v-if="name === 'previous'">
            <rect x="4" y="5" width="3" height="14" rx=".8" />
            <path
                d="M19 5.5a.8.8 0 0 0-1.2-.7L7.5 11.3a.8.8 0 0 0 0 1.4l10.3 6.5a.8.8 0 0 0 1.2-.7Z"
            />
        </template>
        <template v-else-if="name === 'next'">
            <rect x="17" y="5" width="3" height="14" rx=".8" />
            <path
                d="M5 5.5a.8.8 0 0 1 1.2-.7l10.3 6.5a.8.8 0 0 1 0 1.4L6.2 19.2a.8.8 0 0 1-1.2-.7Z"
            />
        </template>
        <template v-else-if="name === 'pause'">
            <rect x="6" y="4" width="4" height="16" rx="1.2" />
            <rect x="14" y="4" width="4" height="16" rx="1.2" />
        </template>
        <path
            v-else
            d="M7 4.5a1 1 0 0 1 1.5-.86l12 7.5a1 1 0 0 1 0 1.72l-12 7.5A1 1 0 0 1 7 19.5Z"
        />
    </svg>
</template>
<script setup>
defineProps({ name: { type: String, default: 'play' } })
</script>

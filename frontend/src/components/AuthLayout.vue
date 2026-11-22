<template>
    <main class="auth-container">
        <div class="auth-brand"><span class="brand-mark">♫</span> 音乐 / MUSIC</div>
        <section class="auth-stage">
            <aside class="auth-story" aria-label="音乐与你">
                <span class="eyebrow">YOUR DAILY SOUNDTRACK</span>
                <h1>让生活，<br />有自己的<span>旋律。</span></h1>
                <p>戴上耳机，把世界调成你喜欢的样子。</p>
                <div class="vinyl-art" aria-hidden="true">
                    <div class="vinyl">
                        <div class="vinyl-label">
                            <span>音乐</span><small>SIDE A · 33 RPM</small><i></i>
                        </div>
                    </div>
                    <div class="album-sleeve">
                        <span>THE SOUND<br />OF YOUR<br /><em>EVERYDAY.</em></span
                        ><small>为每一个平凡的日子，留一首歌。</small>
                    </div>
                </div>
                <div class="story-foot">
                    <span class="live-dot"></span> 随时回来，音乐一直在。<span class="edition"
                        >VOL. 01 / MUSIC & LIFE</span
                    >
                </div>
            </aside>
            <section class="auth-box">
                <div class="form-kicker">
                    <span class="logo-icon"
                        ><el-icon :size="20"><slot name="icon"></slot></el-icon></span
                    ><span>很高兴在这里遇见你</span>
                </div>
                <h2>{{ title }}</h2>
                <p class="subtitle">{{ subtitle }}</p>
                <slot></slot>
                <div class="auth-footer"><slot name="footer"></slot></div>
                <div class="form-bottom">音乐与你，每一次相遇都值得珍藏。</div>
            </section>
        </section>
        <div class="page-foot">发现 · 聆听 · 收藏<span>属于你的音乐时刻</span></div>
    </main>
</template>
<script setup>
defineProps({ title: String, subtitle: String })
</script>
<style scoped>
.auth-container {
    min-height: 100svh;
    width: 100%;
    box-sizing: border-box;
    padding: 32px 5vw 22px;
    background: radial-gradient(ellipse at 14% 35%, #e3eddd 0, transparent 55%), #f3f5ef;
    color: #293b2e;
    display: flex;
    flex-direction: column;
    font-family: Inter, 'PingFang SC', 'Microsoft YaHei', sans-serif;
    overflow-x: hidden;
    --el-color-primary: #6a875b;
    --el-text-color-regular: #3d4e40;
    --el-border-color: #d4dece;
    --el-fill-color-blank: #ffffff;
    --el-text-color-placeholder: #7f8d7e;
    --el-color-danger: #c34e43;
}
.auth-brand {
    font-size: 14px;
    font-weight: 600;
    letter-spacing: 2px;
    display: flex;
    gap: 10px;
    align-items: center;
}
.brand-mark {
    font-size: 24px;
    color: #526e43;
}
.auth-stage {
    width: min(1120px, 100%);
    margin: auto;
    display: grid;
    grid-template-columns: 1.15fr 1fr;
    align-items: center;
    gap: 70px;
    padding: 45px 0;
}
.auth-story {
    min-width: 0;
}
.eyebrow {
    font-size: 10px;
    letter-spacing: 3px;
    color: #6c8065;
}
h1 {
    font-weight: 500;
    font-size: clamp(36px, 4.3vw, 60px);
    line-height: 1.35;
    letter-spacing: 2px;
    margin: 23px 0 14px;
}
h1 span {
    color: #64834f;
}
.auth-story > p {
    font-size: 14px;
    color: #6d7e6b;
    line-height: 1.8;
}
.vinyl-art {
    height: 275px;
    position: relative;
    margin: 32px 0 15px;
}
.vinyl {
    width: 255px;
    height: 255px;
    border-radius: 50%;
    position: absolute;
    left: 145px;
    top: 9px;
    background: repeating-radial-gradient(
        circle,
        #141615 0px,
        #141615 2px,
        #242825 3px,
        #111412 4px
    );
    box-shadow: 15px 15px 35px #0007;
    border: 1px solid #363b36;
    display: grid;
    place-items: center;
    transform: rotate(15deg);
}
.vinyl-label {
    width: 92px;
    height: 92px;
    border-radius: 50%;
    background: #c8d4af;
    color: #303c30;
    display: flex;
    align-items: center;
    justify-content: center;
    flex-direction: column;
    gap: 8px;
    font-size: 20px;
    box-shadow: 0 0 0 6px #080a09;
}
.vinyl-label small {
    font-size: 6px;
    letter-spacing: 1px;
}
.vinyl-label i {
    width: 6px;
    height: 6px;
    border-radius: 50%;
    background: #111;
}
.album-sleeve {
    position: absolute;
    left: 5px;
    top: 0;
    width: 230px;
    height: 260px;
    box-sizing: border-box;
    padding: 26px 23px;
    background: linear-gradient(145deg, #bccca8, #728a70);
    transform: rotate(-7deg);
    box-shadow: 0 18px 40px #0006;
    display: flex;
    flex-direction: column;
    justify-content: space-between;
    overflow: hidden;
    color: #22372a;
}
.album-sleeve:after {
    content: '';
    position: absolute;
    width: 210px;
    height: 210px;
    border: 1px solid #e7efd955;
    border-radius: 50%;
    left: 80px;
    top: 110px;
    box-shadow:
        0 0 0 15px #e7efd915,
        0 0 0 30px #e7efd910;
}
.album-sleeve > span {
    font-size: 29px;
    line-height: 1.12;
    font-weight: 800;
    letter-spacing: -1px;
}
.album-sleeve em {
    font-style: normal;
    color: #f6f4e7;
}
.album-sleeve > small {
    font-size: 8px;
    z-index: 1;
    letter-spacing: 1px;
}
.story-foot {
    display: flex;
    align-items: center;
    gap: 8px;
    font-size: 10px;
    color: #70816b;
}
.live-dot {
    width: 5px;
    height: 5px;
    border-radius: 50%;
    background: #789564;
}
.edition {
    margin-left: auto;
    font-size: 8px;
    color: #7b8b76;
    letter-spacing: 1px;
}
.auth-box {
    padding: 38px 38px 25px;
    background: #ffffff;
    border: 1px solid #dbe4d4;
    border-radius: 22px;
    box-shadow: 0 25px 80px #53644712;
    box-sizing: border-box;
    min-width: 0;
}
.form-kicker {
    display: flex;
    align-items: center;
    gap: 10px;
    font-size: 11px;
    letter-spacing: 1px;
    color: #718269;
}
.logo-icon {
    width: 36px;
    height: 36px;
    border-radius: 12px;
    background: #edf2e6;
    color: #6d885b;
    display: grid;
    place-items: center;
}
h2 {
    font-size: 25px;
    font-weight: 500;
    letter-spacing: 1px;
    margin: 24px 0 9px;
}
.subtitle {
    font-size: 12px;
    color: #75836e;
    margin: 0 0 28px;
    line-height: 1.7;
}
.auth-box :deep(.el-form-item) {
    margin-bottom: 23px;
}
.auth-box :deep(.el-input__wrapper) {
    height: 47px;
    box-sizing: border-box;
    background: #f7f9f3;
    box-shadow: 0 0 0 1px #dce4d5 inset;
    border-radius: 9px;
    transition: box-shadow 0.2s;
}
.auth-box :deep(.el-input__wrapper.is-focus) {
    box-shadow: 0 0 0 1px #8da478 inset;
}
.auth-box :deep(.el-input__inner) {
    color: #30402e;
    font-size: 13px;
}
.auth-box :deep(.el-input__prefix) {
    color: #8b9b80;
}
.auth-box :deep(.auth-button) {
    height: 47px;
    width: 100%;
    background: #71915b;
    color: #ffffff;
    border: 0;
    border-radius: 9px;
    font-size: 14px;
    letter-spacing: 3px;
    font-weight: 600;
    box-shadow: none;
}
.auth-box :deep(.auth-button:hover) {
    background: #62804d;
    transform: none;
    box-shadow: none;
}
.auth-box :deep(.quick-actions) {
    border-top: 1px solid #e5ebdf;
    margin-top: 8px;
    padding-top: 20px;
    gap: 55px;
}
.auth-box :deep(.quick-action) {
    color: #718266;
    font-size: 12px;
}
.auth-box :deep(.action-icon) {
    width: 32px;
    height: 32px;
    background: #f0f4e9;
    color: #75905f;
    border-radius: 10px;
    font-size: 17px;
}
.auth-box :deep(.quick-action:hover) {
    color: #527140;
    transform: none;
}
.auth-box :deep(.quick-action:hover .action-icon) {
    background: #e7eedc;
    color: #527140;
    box-shadow: none;
}
.auth-footer {
    font-size: 12px;
    text-align: center;
    color: #6d7e6b;
}
.auth-footer :deep(span) {
    color: #71915b;
    cursor: pointer;
    margin-left: 8px;
}
.form-bottom {
    font-size: 10px;
    color: #8b9882;
    text-align: center;
    letter-spacing: 0.5px;
    margin-top: 24px;
}
.auth-box :deep(.back-login) {
    color: #678050;
    font-size: 12px;
    margin: 6px 0 0;
}
.auth-box :deep(.code-button) {
    color: #71915b;
}
.auth-box :deep(.el-input-group__append) {
    background: #eef3e6;
    border: 0;
    box-shadow: 0 0 0 1px #dce4d5 inset;
}
.auth-box :deep(.el-form-item__error) {
    font-size: 11px;
}
.page-foot {
    font-size: 10px;
    letter-spacing: 2px;
    color: #8a9784;
    display: flex;
    justify-content: space-between;
    margin-top: 10px;
}
@media (max-width: 850px) {
    .auth-stage {
        gap: 30px;
    }
    .auth-box {
        padding: 30px 25px;
    }
    .vinyl {
        left: 75px;
        width: 220px;
        height: 220px;
    }
    .album-sleeve {
        width: 195px;
        height: 230px;
    }
    .album-sleeve > span {
        font-size: 25px;
    }
    .vinyl-art {
        height: 245px;
    }
    .edition {
        display: none;
    }
}
@media (max-width: 650px) {
    .auth-container {
        padding: 22px 20px;
        min-height: 100svh;
    }
    .auth-stage {
        display: block;
        width: min(420px, 100%);
        padding: 35px 0;
    }
    .auth-story {
        display: none;
    }
    .auth-box {
        padding: 28px 25px;
    }
    .page-foot {
        font-size: 9px;
        letter-spacing: 1px;
    }
    .form-bottom {
        margin-top: 22px;
    }
}
@media (prefers-reduced-motion: reduce) {
    * {
        transition: none !important;
    }
}
</style>

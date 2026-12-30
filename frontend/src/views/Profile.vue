<template>
    <div class="profile-page">
        <div class="page-title">编辑个人资料</div>

        <div class="profile-content">
            <div class="profile-form">
                <!-- 昵称 -->
                <div class="form-item">
                    <div class="form-label">昵称：</div>
                    <el-input v-model="form.nickname" class="nickname-input" maxlength="20" />
                </div>

                <!-- 简介 -->
                <div class="form-item description-item">
                    <div class="form-label">简介：</div>
                    <div class="signature-wrapper">
                        <el-input
                            v-model="form.signature"
                            type="textarea"
                            :rows="4"
                            maxlength="200"
                            resize="none"
                            class="signature-input"
                        />
                        <div class="signature-count">{{ 200 - form.signature.length }}</div>
                    </div>
                </div>

                <!-- 性别 -->
                <div class="form-item">
                    <div class="form-label">性别：</div>
                    <el-radio-group v-model="form.gender">
                        <el-radio :value="1">男</el-radio>
                        <el-radio :value="2">女</el-radio>
                    </el-radio-group>
                </div>

                <!-- 生日 -->
                <div class="form-item">
                    <div class="form-label">生日：</div>
                    <div class="birthday-select">
                        <el-select v-model="birthday.year" placeholder="年份">
                            <el-option
                                v-for="year in years"
                                :key="year"
                                :label="year + '年'"
                                :value="year"
                            />
                        </el-select>
                        <el-select v-model="birthday.month" placeholder="月份">
                            <el-option
                                v-for="month in 12"
                                :key="month"
                                :label="month + '月'"
                                :value="month"
                            />
                        </el-select>
                        <el-select v-model="birthday.day" placeholder="日期">
                            <el-option
                                v-for="day in days"
                                :key="day"
                                :label="day + '日'"
                                :value="day"
                            />
                        </el-select>
                    </div>
                </div>

                <!-- 地区 -->
                <div class="form-item">
                    <div class="form-label">地区：</div>
                    <div class="region-select">
                        <el-select v-model="form.province" placeholder="请选择省份" @change="onProvinceChange">
                            <el-option
                                v-for="province in provinces"
                                :key="province.value"
                                :label="province.label"
                                :value="province.value"
                            />
                        </el-select>
                        <el-select v-model="form.city" placeholder="请选择城市">
                            <el-option
                                v-for="city in cities"
                                :key="city.value"
                                :label="city.label"
                                :value="city.value"
                            />
                        </el-select>
                    </div>
                </div>
            </div>

            <!-- 头像 -->
            <div class="avatar-area">
                <div class="avatar-wrapper" @click="handleAvatarClick">
                    <el-avatar :size="120" :src="form.avatar || avatar">
                        <el-icon>
                            <Picture />
                        </el-icon>
                    </el-avatar>
                    <div class="avatar-mask">
                        <el-icon>
                            <Picture />
                        </el-icon>
                        <span>更换头像</span>
                    </div>
                </div>
                <input
                    ref="avatarInput"
                    type="file"
                    accept="image/*"
                    style="display: none"
                    @change="handleAvatarChange"
                />
            </div>
        </div>

        <!-- 按钮 -->
        <div class="button-area">
            <el-button class="save-button" type="primary" @click="handleSave">保存</el-button>
            <el-button class="cancel-button" @click="handleCancel">取消</el-button>
        </div>
    </div>
</template>

<script setup>
import { reactive, ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Picture } from '@element-plus/icons-vue'
import avatar from '../assets/default.jpg'
import { getUserInfo, updateProfile, uploadAvatar } from '../api/user'
import { regionData, regionLabels, provinceOrder, cityDisplay } from '../utils/regionData'

const router = useRouter()

const form = reactive({
    nickname: '',
    signature: '',
    gender: 0,
    province: '',
    city: '',
    avatar: ''
})

const birthday = reactive({ year: '', month: '', day: '' })
const avatarInput = ref(null)

const currentYear = new Date().getFullYear()
const years = Array.from({ length: 100 }, (_, i) => currentYear - i)
const days = Array.from({ length: 31 }, (_, i) => i + 1)

// 左侧：直辖市/特别行政区分组 + 各省，显示带后缀；值仍为短名以兼容已存数据
const provinces = provinceOrder.map((value) => ({ value, label: regionLabels[value] || value }))

// 右侧：随所选省份联动，显示“xx市/xx自治州”等全名；值为短名
const cities = computed(() => {
    const names = Object.hasOwn(regionData, form.province) ? regionData[form.province] : []
    return names.map((value) => ({ value, label: cityDisplay(value) }))
})

// 仅在用户切换省份时校验城市，保留旧资料中的历史地区值。
function onProvinceChange() {
    if (!cities.value.some(({ value }) => value === form.city)) form.city = ''
}

// 加载用户信息
const loadUserInfo = async () => {
    try {
        const res = await getUserInfo()
        if (!res?.success) throw new Error(res?.message || '获取用户信息失败')

        const data = res.data
        form.nickname = data.nickname || ''
        form.signature = data.signature || ''
        form.gender = data.gender || 0
        form.province = data.province || ''
        form.city = data.city || ''
        form.avatar = data.avatar || ''

        if (data.birthday) {
            const date = new Date(data.birthday)
            birthday.year = date.getFullYear()
            birthday.month = date.getMonth() + 1
            birthday.day = date.getDate()
        }
    } catch (error) {
        ElMessage.error('获取个人资料失败')
        router.push('/main')
    }
}

// 触发头像选择
const handleAvatarClick = () => {
    avatarInput.value?.click()
}

// 头像上传
const handleAvatarChange = async (event) => {
    const file = event.target.files[0]
    if (!file) return

    if (!file.type.startsWith('image/')) {
        ElMessage.warning('请选择图片文件')
        event.target.value = ''
        return
    }

    if (file.size > 5 * 1024 * 1024) {
        ElMessage.warning('图片不能超过5MB')
        event.target.value = ''
        return
    }

    try {
        const res = await uploadAvatar(file)
        if (!res?.success) throw new Error(res?.message || '头像上传失败')

        form.avatar = res.data
        ElMessage.success('头像上传成功')
    } catch (error) {
        ElMessage.error(error.message || '头像上传失败')
    }

    event.target.value = ''
}

// 保存
const handleSave = async () => {
    if (form.signature.length > 200) {
        ElMessage.warning('个人简介最多200字')
        return
    }
    if (form.nickname.length > 20) {
        ElMessage.warning('昵称最多20字')
        return
    }
    if (!form.nickname.trim()) {
        ElMessage.warning('请输入昵称')
        return
    }

    let birthdayValue = null
    if (birthday.year && birthday.month && birthday.day) {
        birthdayValue = `${birthday.year}-${String(birthday.month).padStart(2, '0')}-${String(birthday.day).padStart(2, '0')}`
    }

    const data = {
        nickname: form.nickname,
        signature: form.signature,
        gender: form.gender,
        birthday: birthdayValue,
        province: form.province,
        city: form.city,
        avatar: form.avatar
    }

    try {
        const res = await updateProfile(data)
        if (!res?.success) throw new Error(res?.message || '保存失败')

        ElMessage.success('个人资料保存成功')
        router.push('/main')
    } catch (error) {
        ElMessage.error(error.response?.data?.message || error.message || '个人资料保存失败')
    }
}

// 取消
const handleCancel = () => {
    router.push('/main')
}

onMounted(loadUserInfo)
</script>

<style scoped>
.profile-page {
    width: 100%;
    min-height: 100%;
    box-sizing: border-box;
    padding: 35px 50px;
    background-color: #f5f5f5;
}

.page-title {
    width: 100%;
    padding-bottom: 20px;
    font-size: 22px;
    font-weight: 500;
    color: #333;
}

.profile-content {
    display: flex;
    padding-top: 35px;
}

.profile-form {
    width: 600px;
}

.form-item {
    display: flex;
    align-items: center;
    margin-bottom: 25px;
}

.description-item {
    align-items: flex-start;
}

.form-label {
    width: 65px;
    flex-shrink: 0;
    font-size: 14px;
    color: #666;
    line-height: 32px;
}

.nickname-input {
    width: 420px;
}

.signature-wrapper {
    position: relative;
    width: 420px;
}

.signature-input {
    width: 100%;
}

.signature-count {
    position: absolute;
    left: 15px;
    bottom: 10px;
    z-index: 2;
    font-size: 12px;
    line-height: 16px;
    color: #999;
    pointer-events: none;
}

.profile-form :deep(.el-input__wrapper) {
    background-color: #eee;
    box-shadow: 0 0 0 1px #d8d8d8 inset;
    border-radius: 8px;
}

.profile-form :deep(.el-input__wrapper.is-focus) {
    background-color: #eee;
    box-shadow: 0 0 0 1px #bfbfbf inset;
}

.profile-form :deep(.el-textarea__inner) {
    width: 100%;
    height: 160px;
    box-sizing: border-box;
    padding: 12px 15px 35px;
    background-color: #eee;
    border: none;
    border-radius: 8px;
    box-shadow: 0 0 0 1px #d8d8d8 inset;
    transition: box-shadow 0.2s;
}

.profile-form :deep(.el-textarea__inner:focus) {
    background-color: #eee;
    box-shadow: 0 0 0 1px #bfbfbf inset;
}

.form-item :deep(.el-radio) {
    margin-right: 25px;
}

.form-item :deep(.el-radio__label) {
    color: #555;
}

.birthday-select {
    display: flex;
    gap: 10px;
}

.birthday-select .el-select {
    width: 120px;
}

.region-select {
    display: flex;
    gap: 10px;
}

.region-select .el-select {
    width: 180px;
}

.profile-form :deep(.el-select__wrapper) {
    background-color: #eee;
    border-radius: 8px;
    box-shadow: 0 0 0 1px #d8d8d8 inset;
}

.profile-form :deep(.el-select__wrapper.is-focused) {
    background-color: #eee;
    box-shadow: 0 0 0 1px #bfbfbf inset;
}

.avatar-area {
    width: 200px;
    flex-shrink: 0;
    display: flex;
    flex-direction: column;
    align-items: center;
    padding-top: 5px;
}

.avatar-wrapper {
    position: relative;
    width: 120px;
    height: 120px;
    border-radius: 50%;
    overflow: hidden;
    cursor: pointer;
}

.avatar-wrapper :deep(.el-avatar) {
    border: 1px solid #ddd;
}

.avatar-mask {
    position: absolute;
    inset: 0;
    display: flex;
    flex-direction: column;
    justify-content: center;
    align-items: center;
    gap: 4px;
    color: #fff;
    background: rgba(0, 0, 0, 0.45);
    opacity: 0;
    transition: opacity 0.2s;
    font-size: 13px;
}

.avatar-wrapper:hover .avatar-mask {
    opacity: 1;
}

.button-area {
    display: flex;
    gap: 12px;
    margin-top: 20px;
    padding-left: 65px;
}

.save-button,
.cancel-button {
    width: 100px;
    border-radius: 20px;
}
</style>

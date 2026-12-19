<template>
  <div class="register-container">
    <div class="register-shell">
      <AuthBrandPanel />
      <div class="register-box">
      <div class="register-header">
        <span class="register-eyebrow">校园体育 · CAMPUS SPORTS</span><h1>开启你的运动之旅</h1>
        <p>完善个人资料，加入校园赛事</p>
      </div>
      <el-form
        ref="formRef"
        :model="registerForm"
        :rules="rules"
        class="register-form"
        label-position="top"
      >
        <el-form-item label="用户名" prop="username">
          <el-input v-model="registerForm.username" placeholder="请输入用户名" />
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input v-model="registerForm.password" type="password" placeholder="请输入密码" show-password />
        </el-form-item>
        <el-form-item label="确认密码" prop="confirmPassword">
          <el-input v-model="registerForm.confirmPassword" type="password" placeholder="请再次输入密码" show-password />
        </el-form-item>
        <el-form-item label="真实姓名" prop="realName">
          <el-input v-model="registerForm.realName" placeholder="请输入真实姓名" />
        </el-form-item>
        <el-form-item label="学号" prop="studentNo">
          <el-input v-model="registerForm.studentNo" placeholder="请输入学号" />
        </el-form-item>
        <el-form-item label="学院" prop="collegeId">
          <el-select v-model="registerForm.collegeId" clearable filterable placeholder="请选择学院" style="width: 100%">
            <el-option v-for="college in colleges" :key="college.id" :label="college.name" :value="college.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="班级" prop="className">
          <el-input v-model="registerForm.className" placeholder="请输入班级" />
        </el-form-item>
        <el-form-item label="手机号" prop="phone">
          <el-input v-model="registerForm.phone" placeholder="请输入手机号" />
        </el-form-item>
        <el-form-item label="性别" prop="gender">
          <el-radio-group v-model="registerForm.gender">
            <el-radio value="M">男</el-radio>
            <el-radio value="F">女</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="loading" @click="handleRegister">注 册</el-button>
          <el-button @click="router.push('/login')">返回登录</el-button>
        </el-form-item>
      </el-form>
      </div>
    </div>
    <div class="auth-footer">校园体育赛事管理平台 · 让运动成为校园的日常</div>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import AuthBrandPanel from './AuthBrandPanel.vue'
import { useUserStore } from '@/stores/user'
import { ElMessage, FormInstance, FormRules } from 'element-plus'
import { get } from '@/utils/request'

const router = useRouter()
const userStore = useUserStore()

const formRef = ref<FormInstance>()
const loading = ref(false)
const colleges = ref<{ id: number; name: string }[]>([])
onMounted(async () => {
  try {
    colleges.value = (await get<{ id: number; name: string }[]>('/colleges')).data
  } catch {
    // 请求错误由全局提示处理
  }
})

const registerForm = reactive({
  username: '',
  password: '',
  confirmPassword: '',
  realName: '',
  studentNo: '',
  collegeId: undefined as number | undefined,
  className: '',
  phone: '',
  gender: 'M'
})

const validateConfirmPassword = (_rule: any, value: string, callback: any) => {
  if (value !== registerForm.password) {
    callback(new Error('两次输入的密码不一致'))
  } else {
    callback()
  }
}

const rules: FormRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { min: 4, max: 20, message: '用户名长度为4-20个字符', trigger: 'blur' }
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, max: 20, message: '密码长度为6-20个字符', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入密码', trigger: 'blur' },
    { validator: validateConfirmPassword, trigger: 'blur' }
  ],
  realName: [
    { required: true, message: '请输入真实姓名', trigger: 'blur' }
  ]
}

async function handleRegister() {
  if (!formRef.value) return

  await formRef.value.validate(async (valid) => {
    if (!valid) return

    loading.value = true
    try {
      await userStore.doRegister(registerForm)
      ElMessage.success('注册成功，请登录')
      router.push('/login')
    } catch (error: any) {
      ElMessage.error(error.message || '注册失败')
    } finally {
      loading.value = false
    }
  })
}
</script>

<style lang="scss" scoped>
.register-container { min-height: 100vh; display: flex; flex-direction: column; align-items: center; justify-content: center; padding: 32px 24px; background: radial-gradient(ellipse at 15% 20%, #e6edf0, transparent 55%), var(--app-canvas); }
.register-shell { width: min(1120px, 100%); display: grid; grid-template-columns: minmax(250px, .82fr) minmax(0, 1.18fr); background: #fff; border: 1px solid var(--app-border); border-radius: 22px; overflow: hidden; box-shadow: 0 20px 70px rgb(20 33 38 / 11%); }
.register-box { align-self: center; padding: 36px 46px; min-width: 0; }
.register-header { margin-bottom: 24px; padding-bottom: 20px; border-bottom: 1px solid var(--el-border-color-lighter); }
.register-eyebrow { font-size: 12px; color: #566a73; letter-spacing: .8px; }
.register-header h1 { font-size: 26px; color: var(--app-ink); margin: 12px 0 8px; font-weight: 600; }
.register-header p { font-size: 13px; color: var(--app-muted); margin: 0; }
.register-form { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0 22px; }
.register-form :deep(.el-form-item) { min-width: 0; margin-bottom: 18px; }
.register-form :deep(.el-form-item__label) { font-size: 13px; color: var(--app-ink-secondary); }
.register-form :deep(.el-form-item:last-child) { grid-column: 1 / -1; margin: 4px 0 0; }
.register-form :deep(.el-form-item:last-child .el-form-item__content) { gap: 10px; }
.auth-footer { color: var(--app-muted); margin-top: 22px; font-size: 12px; text-align: center; letter-spacing: .3px; }
@media (max-width: 960px) {
  .register-box { padding: 30px; }
  .register-form { grid-template-columns: 1fr; }
  .register-shell { grid-template-columns: minmax(230px, .8fr) minmax(0, 1.2fr); }
}
@media (max-width: 680px) {
  .register-container { padding: 24px 16px; }
  .register-shell { grid-template-columns: 1fr; border-radius: 18px; }
  .register-box { padding: 26px 24px; }
  .register-header h1 { font-size: 23px; }
  .auth-footer { font-size: 12px; line-height: 1.7; }
}
</style>

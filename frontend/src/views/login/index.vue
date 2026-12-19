<template>
  <div class="login-container">
    <div class="auth-shell">
      <AuthBrandPanel />
      <div class="login-box">
      <div class="login-header">
        <span class="login-eyebrow">校园体育赛事管理系统</span><h1>欢迎登录</h1>
        <p>登录账号，开启你的校园赛事之旅</p>
      </div>
      <el-form
        ref="formRef"
        :model="loginForm"
        :rules="rules"
        class="login-form"
        label-position="top"
        @keyup.enter="handleLogin"
      >
        <el-form-item label="登录账号" prop="username">
          <el-input
            v-model="loginForm.username"
            autocomplete="username"
            placeholder="请输入登录账号"
            prefix-icon="User"
            size="large"
          />
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input
            v-model="loginForm.password"
            autocomplete="current-password"
            type="password"
            placeholder="请输入密码"
            prefix-icon="Lock"
            size="large"
            show-password
          />
        </el-form-item>
        <el-form-item>
          <el-button
            type="primary"
            size="large"
            :loading="loading"
            class="login-btn"
            @click="handleLogin"
          >
            登录平台
          </el-button>
        </el-form-item>
        <div class="login-footer">
          <span>还没有账号？</span>
          <router-link to="/register">立即注册</router-link>
        </div>
      </el-form>
      <div class="role-logins">
        <p>按角色快捷登录 <span>点击进入对应工作空间</span></p>
        <button v-for="account in quickAccounts" :key="account.username" type="button"
          :disabled="loading" @click="quickLogin(account.username)">
          <strong>{{ account.label }}</strong><span>{{ account.duty }}</span>
        </button>
      </div>
      <p v-if="quickLoginHint" class="quick-login-hint" role="alert">
        <el-icon><WarningFilled /></el-icon>
        <span>{{ quickLoginHint }}</span>
      </p>
      </div>
    </div>
    <div class="auth-footer">校园体育赛事管理平台 · 让运动成为校园的日常</div>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive } from 'vue'
import AuthBrandPanel from './AuthBrandPanel.vue'
import { useRouter, useRoute } from 'vue-router'
import { useUserStore } from '@/stores/user'
import { ElMessage, FormInstance, FormRules } from 'element-plus'
import { WarningFilled } from '@element-plus/icons-vue'

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()

const formRef = ref<FormInstance>()
const loading = ref(false)

const loginForm = reactive({
  username: '',
  password: ''
})

const rules: FormRules = {
  username: [
    { required: true, message: '请输入登录账号', trigger: 'blur' }
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' }
  ]
}

const quickAccounts = [
  { label: '系统管理员', username: 'admin', duty: '账号、学院与公告管理' },
  { label: '赛事组织者', username: 'demo_manager', duty: '赛事立项、项目指派与排程' },
  { label: '学院负责人', username: 'demo_coach01', duty: '学院代表赛报名审核' },
  { label: '项目负责人', username: 'teacher2', duty: '项目成绩管理与发布' },
  { label: '教师', username: 'teacher_view', duty: '赛事与赛务信息查询' },
  { label: '学生', username: 'student1', duty: '报名、赛程与成绩查询' }
]
const quickLoginHint = ref('')

async function quickLogin(username: string) {
  if (loading.value) return
  loginForm.username = username
  loginForm.password = '123456'
  const success = await handleLogin()
  if (!success) {
    quickLoginHint.value = `快捷登录未成功：若演示账号 ${username} 的密码已被修改，请在密码框中手动输入新密码后登录。`
  }
}

async function handleLogin(): Promise<boolean> {
  if (!formRef.value || loading.value) return false
  quickLoginHint.value = ''

  let valid = false
  try {
    valid = await formRef.value.validate()
  } catch {
    valid = false
  }
  if (!valid) return false

  loading.value = true
  try {
    await userStore.doLogin(loginForm)
    ElMessage.success('登录成功')

    // 跳转到之前的页面或首页；如果 redirect 指向当前角色无权访问的页面，则回首页而不是触发权限警告
    const redirect = route.query.redirect
    let target = typeof redirect === 'string' && redirect.startsWith('/') && !redirect.startsWith('//')
      ? redirect : '/'
    const targetRoles = router.resolve(target).meta.roles as string[] | undefined
    if (targetRoles?.length && !targetRoles.includes(userStore.userInfo?.role || '')) target = '/'
    router.push(target)
    return true
  } catch {
    // 通用请求拦截器已提示具体失败原因。
    return false
  } finally {
    loading.value = false
  }
}
</script>

<style lang="scss" scoped>
.role-logins { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 9px; margin-top: 24px; padding-top: 20px; border-top: 1px solid #e9edec;
  p { grid-column: 1 / -1; font-size: 13px; color: #4e6069; margin: 0 0 4px; span { display: block; margin-top: 5px; color: #5f7078; font-size: 12px; } }
  button { text-align: left; padding: 11px; border-radius: 8px; border: 1px solid #e0e6e8; background: #f8f9fa; color: #3a5360; cursor: pointer;
    strong { display: block; font-size: 13px; } span { display: block; font-size: 12px; margin-top: 4px; color: #5f7078; } &:hover { background: #eef3f5; border-color: #8faab6; } &:disabled { opacity: .6; cursor: wait; }
  }
}

.login-container { min-height: 100vh; display: flex; flex-direction: column; align-items: center; justify-content: center; padding: 40px 24px; background: radial-gradient(ellipse at 15% 20%, #e6edf0, transparent 55%), #f4f5f3; }
.auth-shell { display: grid; grid-template-columns: 1fr 1fr; width: min(1060px, 100%); min-height: 620px; background: #fff; border: 1px solid #dde3e1; border-radius: 22px; overflow: hidden; box-shadow: 0 20px 70px rgb(20 33 38 / 10%); }

.login-box { align-self: center; padding: 40px 52px; min-width: 0; }
.login-header { margin-bottom: 26px; .login-eyebrow { font-size: 12px; color: #566a73; letter-spacing: .5px; } h1 { color: #1f2a30; font-size: 29px; font-weight: 600; margin: 12px 0 8px; } p { font-size: 13px; color: #5f7078; margin: 0; line-height: 1.7; } }
.login-form { :deep(.el-form-item) { margin-bottom: 22px; } :deep(.el-form-item__label) { font-size: 12px; } :deep(.el-input__wrapper) { min-height: 44px; box-shadow: 0 0 0 1px #d6dfe2 inset; } :deep(.el-input__prefix) { color: #74858c; margin-right: 4px; } .login-btn { width: 100%; margin-top: 4px; letter-spacing: 2px; height: 44px; } }
.login-footer { text-align: center; font-size: 13px; color: #5f7078; a { color: #0f766e; text-decoration: none; margin-left: 5px; &:hover { text-decoration: underline; } } }
.demo-accounts { display: flex; flex-wrap: wrap; gap: 9px; margin-top: 28px; padding-top: 23px; border-top: 1px solid #e9edec; p { width: 100%; margin: 0 0 4px; font-size: 12px; color: #4e6069; span { color: #5f7078; font-size: 11px; margin-left: 8px; } } button { flex: 1; display: flex; align-items: center; justify-content: center; gap: 5px; font-size: 12px; white-space: nowrap; padding: 9px 8px; border-radius: 7px; border: 1px solid #e0ebe6; background: #f8f9f7; color: #566a73; cursor: pointer; &:hover { border-color: #9eb6c1; background: #eef3f5; } } }
.auth-footer { color: #5f7078; margin-top: 26px; font-size: 12px; letter-spacing: 1px; text-align: center; }
.quick-login-hint { display: flex; align-items: flex-start; gap: 7px; margin: 12px 0 0; padding: 9px 11px; border: 1px solid #ead4aa; border-radius: 8px; background: #fbf3e3; color: #7a4907; font-size: 12px; line-height: 1.6; .el-icon { flex: none; margin-top: 2px; font-size: 14px; } }
@media (max-width: 960px) { .login-brand { padding: 34px; } .login-box { padding: 40px 32px; } }
@media (max-width: 680px) { .login-container { padding: 24px 16px; } .auth-shell { grid-template-columns: 1fr; min-height: 0; border-radius: 18px; } .login-brand { padding: 24px; min-height: 150px; } .auth-brand-name { font-size: 17px; img { width: 34px; height: 34px; } } .brand-message { margin-top: 22px; } .brand-message h2, .brand-message p, .brand-bottom { display: none; } .brand-eyebrow { font-size: 12px; letter-spacing: 2px; } .auth-track { width: 240px; bottom: -55px; right: -45px; opacity: .5; } .login-box { padding: 30px 26px; } .login-header { margin-bottom: 24px; h1 { font-size: 25px; } } .auth-footer { font-size: 11px; line-height: 1.8; } }
</style>

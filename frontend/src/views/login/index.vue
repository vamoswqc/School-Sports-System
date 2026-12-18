<template>
  <div class="login-container">
    <div class="auth-shell">
      <section class="login-brand">
        <div class="auth-brand-name"><img :src="logo" alt="" /><div>校园体育<span>CAMPUS SPORTS</span></div></div>
        <div class="brand-message"><span class="brand-eyebrow">每一份热爱，都值得上场</span><h2>奔赴热爱<br />超越每一个自己<span>。</span></h2><p>从报名到赛场，从拼搏到荣耀。<br />让校园体育的每一刻，井然有序。</p></div>
        <AthleticsTrack class="auth-track" />
        <div class="brand-bottom"><span>赛事 · 赛程 · 成绩</span><span>一起，让热爱发生 ↗</span></div>
      </section>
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
import AthleticsTrack from '@/components/AthleticsTrack.vue'
import logo from '@/assets/logo.svg'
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
  { label: '系统管理员', username: 'admin', duty: '账号、学院与系统公告' },
  { label: '赛事组织者', username: 'demo_manager', duty: '赛事立项、项目指派与一键排程' },
  { label: '学院负责人', username: 'demo_coach01', duty: '本学院代表赛报名审核' },
  { label: '项目负责人', username: 'teacher2', duty: '负责项目成绩录入、导入与发布' },
  { label: '老师', username: 'teacher_view', duty: '查看赛事与业务信息' },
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

    // 跳转到之前的页面或首页
    const redirect = route.query.redirect
    router.push(typeof redirect === 'string' && redirect.startsWith('/') && !redirect.startsWith('//')
      ? redirect : '/')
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
.role-logins { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 9px; margin-top: 24px; padding-top: 20px; border-top: 1px solid #edf1ee;
  p { grid-column: 1 / -1; font-size: 12px; color: #536e62; margin: 0 0 4px; span { display: block; margin-top: 5px; color: #8c9d96; font-size: 11px; } }
  button { text-align: left; padding: 11px; border-radius: 8px; border: 1px solid #e0eae4; background: #f6faf7; color: #365d4d; cursor: pointer;
    strong { display: block; font-size: 12px; } span { display: block; font-size: 10px; margin-top: 5px; color: #80978b; } &:hover { background: #eaf5ee; border-color: #87b49d; } &:disabled { opacity: .6; cursor: wait; }
  }
}

.login-container { min-height: 100vh; display: flex; flex-direction: column; align-items: center; justify-content: center; padding: 40px 24px; background: radial-gradient(ellipse at 15% 20%, #e4eeea, transparent 55%), #f2f5f3; }
.auth-shell { display: grid; grid-template-columns: 1fr 1fr; width: min(1060px, 100%); min-height: 620px; background: #fff; border: 1px solid #e1e9e5; border-radius: 22px; overflow: hidden; box-shadow: 0 20px 70px rgb(29 62 51 / 8%); }
.login-brand { position: relative; overflow: hidden; display: flex; flex-direction: column; padding: 42px; background: #183c38; color: #e8f5ee; }
.auth-brand-name { position: relative; z-index: 1; display: flex; align-items: center; gap: 12px; font-size: 20px; font-weight: 600; letter-spacing: 2px; img { width: 39px; height: 39px; } span { display: block; font-size: 9px; letter-spacing: 3px; color: #8eafa3; margin-top: 5px; font-weight: 400; } }
.brand-message { position: relative; z-index: 1; margin-top: 68px; }
.brand-eyebrow { color: #a0beae; font-size: 11px; letter-spacing: 3px; }
.brand-message h2 { margin: 20px 0; font-size: clamp(30px, 3vw, 42px); font-weight: 600; line-height: 1.5; letter-spacing: 2px; span { color: #d6b977; } }
.brand-message p { color: #9cb7ab; font-size: 13px; line-height: 2; margin: 0; }
.auth-track { position: absolute; width: 400px; right: -80px; bottom: -18px; color: #a1cbb7; opacity: .7; }
.brand-bottom { z-index: 1; margin-top: auto; padding-top: 100px; display: flex; flex-wrap: wrap; justify-content: space-between; gap: 12px; font-size: 10px; color: #8fafa1; letter-spacing: 1px; }
.login-box { align-self: center; padding: 50px 58px; min-width: 0; }
.login-header { margin-bottom: 30px; .login-eyebrow { font-size: 11px; color: #7f9992; letter-spacing: 1px; } h1 { color: #233d38; font-size: 29px; font-weight: 650; margin: 13px 0 9px; } p { font-size: 12px; color: #93a09e; margin: 0; line-height: 1.7; } }
.login-form { :deep(.el-form-item) { margin-bottom: 22px; } :deep(.el-form-item__label) { font-size: 12px; } :deep(.el-input__wrapper) { min-height: 44px; box-shadow: 0 0 0 1px #dfe8e4 inset; } :deep(.el-input__prefix) { color: #99ada4; margin-right: 4px; } .login-btn { width: 100%; margin-top: 4px; letter-spacing: 2px; height: 44px; } }
.login-footer { text-align: center; font-size: 12px; color: #98a4a0; a { color: #168578; text-decoration: none; margin-left: 5px; &:hover { text-decoration: underline; } } }
.demo-accounts { display: flex; flex-wrap: wrap; gap: 9px; margin-top: 28px; padding-top: 23px; border-top: 1px solid #edf1ee; p { width: 100%; margin: 0 0 4px; font-size: 12px; color: #6d8178; span { color: #a3ada8; font-size: 10px; margin-left: 8px; } } button { flex: 1; display: flex; align-items: center; justify-content: center; gap: 5px; font-size: 11px; white-space: nowrap; padding: 9px 8px; border-radius: 7px; border: 1px solid #e6eee9; background: #f7faf8; color: #6e8a7c; cursor: pointer; &:hover { border-color: #9bc2af; background: #edf5ef; } } }
.auth-footer { color: #9caaa2; margin-top: 26px; font-size: 11px; letter-spacing: 1px; text-align: center; }
.quick-login-hint { display: flex; align-items: flex-start; gap: 7px; margin: 12px 0 0; padding: 9px 11px; border: 1px solid #f0d79f; border-radius: 8px; background: #fff8e8; color: #8a6420; font-size: 12px; line-height: 1.6; .el-icon { flex: none; margin-top: 2px; font-size: 14px; } }
@media (max-width: 960px) { .login-brand { padding: 34px; } .login-box { padding: 40px 32px; } }
@media (max-width: 680px) { .login-container { padding: 24px 16px; } .auth-shell { grid-template-columns: 1fr; min-height: 0; border-radius: 18px; } .login-brand { padding: 24px; min-height: 150px; } .auth-brand-name { font-size: 17px; img { width: 34px; height: 34px; } } .brand-message { margin-top: 22px; } .brand-message h2, .brand-message p, .brand-bottom { display: none; } .brand-eyebrow { font-size: 11px; letter-spacing: 2px; } .auth-track { width: 240px; bottom: -55px; right: -45px; opacity: .5; } .login-box { padding: 30px 26px; } .login-header { margin-bottom: 24px; h1 { font-size: 25px; } } .auth-footer { font-size: 10px; line-height: 1.8; } }
</style>

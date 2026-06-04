import { createSSRApp } from "vue";
import App from "./App.vue";
// 导出函数名必须为 createApp，内部用 createSSRApp 创建实例
export function createApp() {
	const app = createSSRApp(App);
	return { app };
}

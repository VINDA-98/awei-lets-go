# 阿伟就出发

一台安卓手机就能开局的线下聚会游戏。题库、发牌、投票和本局进度均在手机本地处理，飞行模式也能玩。

## 瞎掰王

3–20 人。开局设置大聪明、卧底和瞎掰王的人数。卧底看真实词条和释义，其余玩家看同一条公开线索。轮流发言时，瞎掰王现场编说法，大聪明讨论后指认卧底。提交的人选全是卧底就获胜。

所有人看完牌后，裁判可按住查看卧底、真实词条和大聪明，松手即遮挡。内置 800 条带释义和范围线索的词条，当轮词库抽完前不会重复。

## 双队猜词

每队 3–20 人。答题队先从 800 个词条中搜索、点选、随机抽取，或手输词条和 1–3 条提示。每条提示最多 10 字。答题队先传阅真词条，然后传给猜词队；猜词队随机一位卧底也能看到真词条，其他人只看到同一组范围提示。

两队看完牌后，裁判可以私看卧底和真词条。公开页保留提示并累计提问次数。猜词结束后，答题队每人封一票，最后一票提交后一起揭晓。

## 构建和安装

使用 Kotlin、Jetpack Compose 和 Material 3。需要 JDK 17、Android SDK Platform 35 与 Build Tools 35.0.0。应用最低版本为 Android 7.0（API 24）。

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

构建生成 `app/build/outputs/apk/debug/app-debug.apk`。把 APK 传到安卓手机，从文件管理器打开并按提示安装。

从 `0.1.0` 升级时，新玩法会重新开局，并读取兼容的旧玩家设置。

## 词库

`app/src/main/assets/bluff_terms.json` 保存瞎掰王的词名、释义和公开线索。`guess_terms.json` 保存猜词词条及范围提示。实际使用时可离线读取两份内置词库。植物学例词可查阅 [植物智的阿月浑子条目](https://www.iplant.cn/info/Pistacia%20vera) 和 [王不留行条目](https://www.iplant.cn/info/Gypsophila%20vaccaria)。

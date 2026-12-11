# 阿伟就出发

一台安卓手机就能开局的线下聚会游戏。题库、发牌、投票和本局进度均在手机本地处理，飞行模式也能玩。

## 瞎掰王

3–20 人。设置大聪明、卧底和瞎掰王的人数后，把手机交给裁判。裁判可搜索或随机抽取内置词，选词时只展示词名。裁判也可为本局自定义词名和真实释义。选好后确认发牌。

全员看到同一个词条，只有卧底额外看到真实释义。瞎掰王围绕词条编故事，卧底用自己的话解释词条的真实意思，大聪明听完后选出说法最像真实释义的人。提交的人选全是卧底就获胜。

发牌结束后，裁判可按住查看卧底、本局词条和大聪明，松手即遮挡。结算后全员可以一起查看真实释义。内置 5000 条带释义的词条，随机抽取优先推荐还没用过的词。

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

`app/src/main/assets/bluff_terms.json` 保存瞎掰王的词名与释义。释义先说清词义，再按需补一句来历、用途或场景，方便玩家用自己的话复述。为聚会创作的词在释义末尾注明「原创词」。`guess_terms.json` 保存猜词词条及范围提示。两份内置词库均可离线读取。

词条释义参考了词典、博物馆和科普资料。[《成语典》](https://dict.idioms.moe.edu.tw/search.jsp?la=0) · [植物智的阿月浑子条目](https://www.iplant.cn/info/Pistacia%20vera) · [王不留行条目](https://www.iplant.cn/info/Gypsophila%20vaccaria) · [故宫博物院的龙鳞装条目](https://www.dpm.org.cn/lemmas/241751.html) · [香港天文台的雨幡洞条目](https://my.weather.gov.hk/sc/education/weather/clouds/00472-fallstreak-hole.html)

「王不留行」的名字来历见古籍引文，词条所指的植物种子可查华中农业大学药用植物研究所资料。[《古今图书集成》所引《本草纲目》](https://upload.wikimedia.org/wikipedia/commons/b/b3/NLC892-411999021002-93688_%E6%AC%BD%E5%AE%9A%E5%8F%A4%E4%BB%8A%E5%9C%96%E6%9B%B8%E9%9B%86%E6%88%90_%E7%AC%AC3650%E5%86%8A.pdf#page=75) · [华中农业大学药用植物研究所的药材资料](https://imp.hzau.edu.cn/info/1056/1211.htm)

新增词中，「雪夜访戴」见于《世说新语》，「德罗斯特效应」得名于旧可可粉包装，「佩蕾之发」是细丝状的火山玻璃。[《世说新语·任诞》](https://ctext.org/text.pl?if=en&node=91681&remap=gb&show=parallel) · [荷兰 Kijk & Luistermuseum 藏品](https://www.collectiegelderland.nl/kijkenluistermuseum/object/e476558f-8892-1f98-48cd-e56d1bc5ba1c) · [美国地质调查局的佩蕾之发资料](https://www.usgs.gov/publications/some-characteristics-peles-hair)

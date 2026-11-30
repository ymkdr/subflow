# 黄金语料回归（SF-305）

固定 10 条 JSUT 日语朗读，带人工转写，用来防止 ASR 改动退步。

- 数据：JSUT basic5000，CC-BY-SA 4.0，Shinnosuke Takamichi 实验室；
- 音频不放进仓库，脚本从本地 parquet 读取；
- 参考文本在 `jsut10.json`。

## 运行

```powershell
$py = 'C:\Users\<user>\.dsh\dsh-runtimes\dsh-primary-runtime\dependencies\python\python.exe'
& $py tools\golden\run_jsut10.py --parquet 'D:\字幕生成\.tmp-eval\jsut-00000.parquet'
```

默认模型目录 `D:\字幕生成\.tmp-models\sensevoice`，可用 `--model` 覆盖。

## 判定

- 逐条打印 CER 和参考/识别文本；
- 总 CER 超过 `--max-cer`（默认 0.15）时退出码为 1；
- 2026-11-30 基线：**总 CER 3.1%**（6/194），10 条全部通过。

> 这是干净朗读基线，不代表访谈/日剧/游戏的实际准确率；in-domain 仍缺日文参考。
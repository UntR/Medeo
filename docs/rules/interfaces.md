# Medeo 接口清单

整理自 2026-10-29 的 Medeo 接口清单。探测状态沿用原始记录。

## CMS V10 / apijson（99 条）

保留原始 URL，包括 HTTP、HTTPS 和路径变体。93 条 JSON 候选随 APK 提供，6 条显式 XML 入口在规则目录中标为当前客户端不支持。

| # | 名称 | 接口 URL | 发现来源 | 本次探测 |
| --- | --- | --- | --- | --- |
| 1 | 154.219.117.232:9981 | `http://154.219.117.232:9981/jacloudapi.php/provide/vod` | tvbox-master | 未探测 |
| 2 | 91md.me | `http://91md.me/api.php/provide/vod` | tvbox-master | 未探测 |
| 3 | api.11bat.com | `http://api.11bat.com/api.php/provide/vod/at/xml` | tvbox-master | 未探测 |
| 4 | api.guangsuapi.com | `http://api.guangsuapi.com/api.php/provide/vod/from/gsm3u8` | tvbox-master | 未探测 |
| 5 | api.sexnguon.com | `http://api.sexnguon.com/api.php/provide/vod` | tvbox-master | 未探测 |
| 6 | 蓝鲸资源? | `http://apilj.com/api.php/provide/vod` | 连通性测试 | 可播 |
| 7 | apilj.com | `http://apilj.com/api.php/provide/vod/at/json` | tvbox-master | 未探测 |
| 8 | bt4.cc | `http://bt4.cc/api.php/provide/vod/from/mdm3u8` | tvbox-master | 未探测 |
| 9 | 电影天堂 | `http://caiji.dyttzyapi.com/api.php/provide/vod` | Obsidian 视频接口、tvbox-master、连通性测试 | 媒体失败(403) |
| 10 | cj.ffzyapi.com | `http://cj.ffzyapi.com/api.php/provide/vod` | gao-master、tvbox-master | 未探测 |
| 11 | cj.ffzyapi.com | `http://cj.ffzyapi.com/api.php/provide/vod/at/xml` | gao-master、tvbox-master | 未探测 |
| 12 | ffzy.tv | `http://ffzy.tv/api.php/provide/vod` | tvbox-master | 未探测 |
| 13 | fhapi9.com | `http://fhapi9.com/api.php/provide/vod` | tvbox-master | 未探测 |
| 14 | lbapiby.com | `http://lbapiby.com/api.php/provide/vod/at/xml` | tvbox-master | 未探测 |
| 15 | madouse.la | `http://madouse.la/api.php/provide/vod` | tvbox-master | 未探测 |
| 16 | tyyszy.com | `http://tyyszy.com/api.php/provide/vod` | tvbox-master | 未探测 |
| 17 | 菲菲资源 | `http://www.feifei67.com/api.php/provide/vod` | tvbox-master、连通性测试 | 搜索受限 |
| 18 | 精品资源 | `http://www.jingpinx.com/api.php/provide/vod` | tvbox-master、连通性测试 | 可播 |
| 19 | www.zzrhgg.com | `http://www.zzrhgg.com/api.php/provide/vod` | tvbox-master | 未探测 |
| 20 | 155api.com | `https://155api.com/api.php/provide/vod` | tvbox-master | 未探测 |
| 21 | 360资源 | `https://360zy.com/api.php/provide/vod` | Obsidian 视频接口、连通性测试 | 可播 |
| 22 | 1080资源 | `https://api.1080zyku.com/inc/apijson.php` | Obsidian 视频接口、连通性测试 | 媒体失败(403) |
| 23 | 百度资源 | `https://api.apibdzy.com/api.php/provide/vod` | Obsidian 视频接口、gao-master、tvbox-master、连通性测试 | 媒体失败(403) |
| 24 | api.apibdzy.com | `https://api.apibdzy.com/api.php/provide/vod/from/dbm3u8` | tvbox-master | 未探测 |
| 25 | api.apilyzy.com | `https://api.apilyzy.com/api.php/provide/vod` | tvbox-master | 未探测 |
| 26 | 滴滴资源 | `https://api.ddapi.cc/api.php/provide/vod` | tvbox-master、连通性测试 | 可播 |
| 27 | 非凡影视 | `https://api.ffzyapi.com/api.php/provide/vod` | Obsidian 视频接口、连通性测试 | 媒体失败(403) |
| 28 | 光速资源 | `https://api.guangsuapi.com/api.php/provide/vod` | Obsidian 视频接口、连通性测试 | 可播 |
| 29 | api.guangsuapi.com | `https://api.guangsuapi.com/api.php/provide/vod/from/gsm3u8` | gao-master、tvbox-master | 未探测 |
| 30 | 快帆资源 | `https://api.kuaifan.tv/api.php/provide/vod` | gao-master、tvbox-master、连通性测试 | 连接失败 |
| 31 | 酷点资源 | `https://api.kudian70.com/api.php/provide/vod` | tvbox-master、连通性测试 | 连接失败 |
| 32 | 猫眼资源 | `https://api.maoyanapi.top/api.php/provide/vod` | Obsidian 视频接口、连通性测试 | 可播 |
| 33 | U酷资源 | `https://api.ukuapi.com/api.php/provide/vod` | Obsidian 视频接口、tvbox-master、连通性测试 | 媒体失败(403) |
| 34 | 无尽资源 | `https://api.wujinapi.me/api.php/provide/vod` | Obsidian 视频接口、连通性测试 | 媒体失败(403) |
| 35 | 新浪资源 | `https://api.xinlangapi.com/xinlangapi.php/provide/vod` | Obsidian 视频接口、连通性测试 | 可播 |
| 36 | api.xinlangapi.com | `https://api.xinlangapi.com/xinlangapi.php/provide/vod/from/xlm3u8` | gao-master、tvbox-master | 未探测 |
| 37 | 优质资源 | `https://api.yzzy-api.com/inc/apijson.php` | Obsidian 视频接口、连通性测试 | 媒体失败(403) |
| 38 | api.zeqaht.com | `https://api.zeqaht.com/api.php/provide/vod` | gao-master、tvbox-master | 未探测 |
| 39 | 最大资源 | `https://api.zuidapi.com/api.php/provide/vod` | Obsidian 视频接口、连通性测试 | 媒体失败(403) |
| 40 | apilj.com | `https://apilj.com/api.php/provide/vod/at/json` | tvbox-master | 未探测 |
| 41 | 速播资源? | `https://apilsbzy1.com/api.php/provide/vod` | tvbox-master、连通性测试 | 可播 |
| 42 | 天腾资源? | `https://apittzy.com/api.php/provide/vod` | tvbox-master、连通性测试 | 连接失败 |
| 43 | 玉兔资源 | `https://apiyutu.com/api.php/provide/vod` | 连通性测试 | 可播 |
| 44 | apiyutu.com | `https://apiyutu.com/api.php/provide/vod/at/xml` | tvbox-master | 未探测 |
| 45 | 暴风资源 | `https://bfzyapi.com/api.php/provide/vod` | Obsidian 视频接口、gao-master、tvbox-master、连通性测试 | 媒体失败(404) |
| 46 | 快车资源 | `https://caiji.kczyapi.com/api.php/provide/vod` | 连通性测试 | 搜索受限 |
| 47 | caiji.kczyapi.com | `https://caiji.kczyapi.com/api.php/provide/vod/from/kcm3u8` | tvbox-master | 未探测 |
| 48 | 茅台资源 | `https://caiji.maotaizy.cc/api.php/provide/vod` | Obsidian 视频接口、连通性测试 | 搜索无结果 |
| 49 | 清河资源? | `https://caiji.qhzyapi.com/api.php/provide/vod` | 连通性测试 | 连接失败 |
| 50 | caiji.qhzyapi.com | `https://caiji.qhzyapi.com/api.php/provide/vod/from/qhm3u8` | tvbox-master | 未探测 |
| 51 | cj.ffzyapi.com | `https://cj.ffzyapi.com/api.php/provide/vod/from/ffm3u8` | tvbox-master | 未探测 |
| 52 | 量子资源 | `https://cj.lziapi.com/api.php/provide/vod` | Obsidian 视频接口、gao-master、tvbox-master、连通性测试 | 媒体失败(404) |
| 53 | cj.lziapi.com | `https://cj.lziapi.com/api.php/provide/vod/at/xml` | gao-master、tvbox-master | 未探测 |
| 54 | cj.lziapi.com | `https://cj.lziapi.com/api.php/provide/vod/from/lzm3u8` | tvbox-master | 未探测 |
| 55 | 如意资源 | `https://cj.rycjapi.com/api.php/provide/vod` | Obsidian 视频接口、连通性测试 | 可播 |
| 56 | cj.vodimg.top | `https://cj.vodimg.top/api.php/provide/vod` | tvbox-master | 未探测 |
| 57 | CK资源 | `https://ckzy.me/api.php/provide/vod` | Obsidian 视频接口、连通性测试 | 搜索无结果 |
| 58 | 豆瓣资源 | `https://dbzy.tv/api.php/provide/vod` | Obsidian 视频接口、连通性测试 | 搜索无结果 |
| 59 | ffzy.tv | `https://ffzy.tv/api.php/provide/vod` | tvbox-master | 未探测 |
| 60 | 海外看 | `https://haiwaikan.com/api.php/provide/vod` | gao-master、tvbox-master、连通性测试 | 搜索受限 |
| 61 | 豪华资源 | `https://hhzyapi.com/api.php/provide/vod` | Obsidian 视频接口、连通性测试 | 可播 |
| 62 | hhzyapi.com | `https://hhzyapi.com/api.php/provide/vod/from/hhm3u8` | gao-master、tvbox-master | 未探测 |
| 63 | iKun资源 | `https://ikunzyapi.com/api.php/provide/vod` | Obsidian 视频接口、连通性测试 | 可播 |
| 64 | 爱奇艺 | `https://iqiyizyapi.com/api.php/provide/vod` | Obsidian 视频接口、连通性测试 | 搜索受限 |
| 65 | 金鹰点播 | `https://jinyingzy.com/api.php/provide/vod` | Obsidian 视频接口 | 未探测 |
| 66 | 金鹰点播 | `https://jinyingzy.com/provide/vod` | 连通性测试 | 可播 |
| 67 | jinyingzy.com | `https://jinyingzy.com/provide/vod/from/jinyingm3u8` | tvbox-master | 未探测 |
| 68 | jkunzyapi.com | `https://jkunzyapi.com/api.php/provide/vod` | tvbox-master | 未探测 |
| 69 | json.heimuer.xyz | `https://json.heimuer.xyz/api.php/provide/vod` | tvbox-master | 未探测 |
| 70 | json.heimuer.xyz | `https://json.heimuer.xyz/api.php/provide/vod/at/json` | tvbox-master | 未探测 |
| 71 | 极速资源 | `https://jszyapi.com/api.php/provide/vod` | Obsidian 视频接口、tvbox-master、连通性测试 | 可播 |
| 72 | jszyapi.com | `https://jszyapi.com/api.php/provide/vod/from/jsm3u8` | gao-master、tvbox-master | 未探测 |
| 73 | 快看资源 | `https://kkzy.me/api.php/provide/vod` | tvbox-master、连通性测试 | 搜索受限 |
| 74 | 乐播资源? | `https://lbapi9.com/api.php/provide/vod` | tvbox-master、连通性测试 | 可播 |
| 75 | 乐视资源? | `https://leshiapi.com/api.php/provide/vod` | gao-master、tvbox-master、连通性测试 | 连接失败 |
| 76 | 樱花资源 | `https://m3u8.apiyhzy.com/api.php/provide/vod` | Obsidian 视频接口、连通性测试 | 搜索受限 |
| 77 | 蘑菇资源 | `https://mgzyz1.com/api.php/provide/vod` | tvbox-master、连通性测试 | 连接失败 |
| 78 | 魔爪资源 | `https://mozhuazy.com/api.php/provide/vod` | Obsidian 视频接口、连通性测试 | 连接失败 |
| 79 | 飘零资源 | `https://p2100.net/api.php/provide/vod` | Obsidian 视频接口、tvbox-master、连通性测试 | 搜索受限 |
| 80 | sewozyapi.com | `https://sewozyapi.com/api.php/provide/vod` | tvbox-master | 未探测 |
| 81 | 鲨鱼资源 | `https://shayuapi.com/api.php/provide/vod` | tvbox-master、连通性测试 | 可播 |
| 82 | 闪播资源? | `https://slapibf.com/api.php/provide/vod` | tvbox-master、连通性测试 | 搜索无结果 |
| 83 | 速博资源 | `https://subocaiji.com/api.php/provide/vod` | Obsidian 视频接口、连通性测试 | 可播 |
| 84 | subocaiji.com | `https://subocaiji.com/api.php/provide/vod/from/subm3u8` | gao-master、tvbox-master | 未探测 |
| 85 | 索鸟资源 | `https://suoniapi.com/api.php/provide/vod` | gao-master、tvbox-master、连通性测试 | 搜索受限 |
| 86 | suoniapi.com | `https://suoniapi.com/api.php/provide/vod/at/xml` | tvbox-master | 未探测 |
| 87 | 天涯资源 | `https://tyyszy.com/api.php/provide/vod` | Obsidian 视频接口、连通性测试 | 搜索受限 |
| 88 | 微娜资源? | `https://vnzyz.com/api.php/provide/vod` | tvbox-master、连通性测试 | 搜索无结果 |
| 89 | vs.okcdn100.top | `https://vs.okcdn100.top/api.php/provide/vod` | tvbox-master | 未探测 |
| 90 | 卧龙资源 | `https://wolongzyw.com/api.php/provide/vod` | Obsidian 视频接口、tvbox-master、连通性测试 | 搜索受限 |
| 91 | www.394tv.com | `https://www.394tv.com/api.php/provide/vod` | tvbox-master | 未探测 |
| 92 | www.888dav.com | `https://www.888dav.com/api.php/provide/vod` | tvbox-master | 未探测 |
| 93 | 飞速资源 | `https://www.feisuzyapi.com/api.php/provide/vod` | 连通性测试 | 连接失败 |
| 94 | www.feisuzyapi.com | `https://www.feisuzyapi.com/api.php/provide/vod/from/fsm3u8` | tvbox-master | 未探测 |
| 95 | 红牛资源 | `https://www.hongniuzy2.com/api.php/provide/vod` | Obsidian 视频接口、连通性测试 | 可播 |
| 96 | www.hongniuzy2.com | `https://www.hongniuzy2.com/api.php/provide/vod/from/hnm3u8` | gao-master、tvbox-master | 未探测 |
| 97 | 魔都资源 | `https://www.mdzyapi.com/api.php/provide/vod` | Obsidian 视频接口、连通性测试 | 可播 |
| 98 | 旺旺短剧 | `https://wwzy.tv/api.php/provide/vod` | Obsidian 视频接口、连通性测试 | 搜索受限 |
| 99 | 金蝉资源 | `https://zy.jinchancaiji.com/api.php/provide/vod` | tvbox-master、连通性测试 | 连接失败 |

## KazumiRules（86 条）

保留原清单中的规则版本、搜索入口、章节方式和弃用状态，供后续兼容性开发参考。Medeo v0.2.0 的规则执行器支持 CMS JSON。

| # | 名称 | 版本 | API | baseURL | 搜索方式 | 章节方式 | deprecated | 搜索/API 入口 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | 7sefun | 1.3 | 4 | `https://www.7sefun.top/` | xpath | xpath | 否 | `https://www.7sefun.top/vodsearch/-------------.html?wd=@keyword` |
| 2 | aafun | 1.2 | 4 | `https://www.moonci.com/` | xpath | xpath | 否 | `https://www.moonci.com/search/-------------.html?wd=@keyword&submit=` |
| 3 | AGE | 1.6 | 5 | `https://www.agedm.io/` | xpath | xpath | 否 | `https://www.agedm.io/search?query=@keyword` |
| 4 | akianime | 1.4 | 4 | `https://www.akianime.cc/` | xpath | xpath | 否 | `https://www.akianime.cc/bgmsearch/-------------.html?wd=@keyword` |
| 5 | baimao | 1.0 | 5 | `https://www.baimaodm.com/` | xpath | xpath | 否 | `https://www.baimaodm.com/s_all?ex=1&kw=@keyword` |
| 6 | dalvdm | 1.2 | 9 | `https://www.sbdl.cc/` | api | xpath | 否 | `https://www.sbdl.cc/index.php/ajax/suggest` |
| 7 | DM84 | 1.4 | 5 | `https://dmbus.cc/` | xpath | xpath | 否 | `https://dmbus.cc/s----------.html?wd=@keyword` |
| 8 | ezdmw | 1.2 | 8 | `https://m.ezdmw.org/` | xpath | xpath | 否 | `https://m.ezdmw.org/Index/search.html?searchText=@keyword` |
| 9 | giriGiriLove | 2.6 | 9 | `https://ani.girigirilove.com` | api | api | 否 | `https://m3u8.girigirilove.com/api.php/Vod/get_list` |
| 10 | LMM | 2.3 | 9 | `https://www.lmm85.com/` | api | xpath | 否 | `https://www.lmm85.com/index.php/ajax/suggest` |
| 11 | mgnacg | 1.2 | 9 | `https://www.mgnacg.com/media/` | api | xpath | 否 | `https://www.mgnacg.com/index.php/ajax/suggest` |
| 12 | moonci | 1.1 | 9 | `https://www.moonci.com/` | api | xpath | 否 | `https://www.moonci.com/index.php/ajax/suggest` |
| 13 | mutefun | 1.5 | 9 | `https://www.mutedm.com/voddetail/` | api | xpath | 否 | `https://www.mutedm.com/index.php/ajax/suggest` |
| 14 | MXdm | 2.4 | 5 | `https://www.dcc3.com` | xpath | xpath | 否 | `https://www.dcc3.com/search/?wd=@keyword` |
| 15 | sorani | 1.0 | 8 | `https://www.sorani.net/` | api | api | 否 | `https://api.sorani.cc/sorani-cms/api/video` |
| 16 | TvTFun | 1.3 | 9 | `https://www.tvtfun.net` | api | xpath | 否 | `https://www.tvtfun.net/api/client/anime` |
| 17 | xfdmneo | 1.1 | 6 | `https://dm1.xfdm.pro/` | xpath | xpath | 否 | `https://dm1.xfdm.pro/search.html?wd=@keyword` |
| 18 | xfdmnext | 1.1 | 8 | `https://next.xifanacg.com/` | api | api | 否 | `https://api.xifanacg.com/rest/v1/rpc/search_animes` |
| 19 | 1ANI | 1.4 | 1 | `https://anime.d1dm.xyz/` | xpath | xpath | 是 | `https://anime.d1dm.xyz/vodsearch/-------------.html?wd=@keyword` |
| 20 | 233dm | 1.0 | 2 | `https://www.233dm.cc` | xpath | xpath | 是 | `https://www.233dm.cc/vs.html?wd=@keyword` |
| 21 | 295yhw | 1.0 | 4 | `https://www.295yhw.com/` | xpath | xpath | 是 | `https://www.295yhw.com/search/-------------.html?wd=@keyword&submit=` |
| 22 | 80tv | 1.0 | 1 | `https://www.80s-tv.com/` | xpath | xpath | 是 | `https://www.80s-tv.com/search.html?wd=@keyword&submit=` |
| 23 | 9ciyuan | 1.3 | 1 | `https://www.jcydm1.com/` | xpath | xpath | 是 | `https://www.jcydm1.com/index.php/vod/search.html?wd=@keyword` |
| 24 | AnFuns | 0.1 | 1 | `https://www.anfuns.org/` | xpath | xpath | 是 | `https://www.anfuns.org/search.html?wd=@keyword` |
| 25 | anime7 | 1.0 | 4 | `https://anime7.top/` | xpath | xpath | 是 | `https://anime7.top/vod-search/?wd=@keyword&submit=` |
| 26 | ant | 0.0.2 | 1 | `https://www.mayi520.org/` | xpath | xpath | 是 | `https://www.mayi520.org/vodsearch/-------------.html?wd=@keyword` |
| 27 | aowu | 2.0 | 6 | `https://www.aowu.tv/` | xpath | xpath | 是 | `https://www.aowu.tv/vods/?wd=@keyword` |
| 28 | BF | 1.1 | 1 | `https://bilfun.cc/` | xpath | xpath | 是 | `https://bilfun.cc/bilfunsearch/-------------.html?wd=@keyword` |
| 29 | bobodm | 1.0 | 4 | `http://www.bobodm.com/` | xpath | xpath | 是 | `http://www.bobodm.com/vodsearch/@keyword-------------.html` |
| 30 | brovod | 1.1 | 2 | `https://www.brovod.com` | xpath | xpath | 是 | `https://www.brovod.com/ss/-------------/?wd=@keyword` |
| 31 | ciyuancheng | 2.0 | 6 | `https://www.cycani.org/` | xpath | xpath | 是 | `https://www.cycani.org/search.html?wd=@keyword` |
| 32 | clicli | 0.5 | 3 | `https://www.clicli.pro` | xpath | xpath | 是 | `https://www.clicli.pro/search.html?wd=@keyword` |
| 33 | cyfz | 1.0 | 4 | `https://www.cyfz.vip/` | xpath | xpath | 是 | `https://www.cyfz.vip/search.html?wd=@keyword` |
| 34 | dlma | 1.1 | 4 | `https://www.dmla5.com/` | xpath | xpath | 是 | `https://www.dmla5.com/search/-------------.html?wd=@keyword` |
| 35 | dmand | 1.1 | 4 | `https://www.88dmw.com/` | xpath | xpath | 是 | `https://www.88dmw.com/index.php?m=vod-search-wd-@keyword` |
| 36 | dmghg | 1.0 | 7 | `https://www.dmghg1.com/` | xpath | xpath | 是 | `https://www.dmghg1.com/index.php/vod/search.html?wd=@keyword` |
| 37 | dms | 1.0 | 2 | `https://www.agedms.com/` | xpath | xpath | 是 | `https://www.agedms.com/index.php/vod/search.html?wd=@keyword` |
| 38 | eacg | 0.0.1 | 1 | `https://eacg1.com` | xpath | xpath | 是 | `https://eacg1.com/vodsearch/-------------.html?wd=@keyword` |
| 39 | enlie | 1.0 | 5 | `https://enlienli.link/` | xpath | xpath | 是 | `https://enlienli.link/vod/search.html?wd=@keyword` |
| 40 | Fantuan | 2.0 | 5 | `https://acgpost.com/` | xpath | xpath | 是 | `https://acgpost.com/search.html?wd=@keyword` |
| 41 | fcdm | 1.0 | 6 | `https://fcdm.org.cn/` | xpath | xpath | 是 | `https://fcdm.org.cn/u/?wd=@keyword` |
| 42 | ffdm | 1.0 | 4 | `https://www.ffdm.cc/` | xpath | xpath | 是 | `https://www.ffdm.cc/search.html?wd=@keyword` |
| 43 | FQDM | 2.0 | 7 | `https://www.fqdm.cc/` | xpath | xpath | 是 | `https://www.fqdm.cc/index.php/vod/search/wd/@keyword.html` |
| 44 | gpjda | 1.0 | 5 | `https://www.gpjda.com/` | xpath | xpath | 是 | `https://www.gpjda.com/search.php?searchword=@keyword` |
| 45 | gugu3 | 1.3 | 5 | `https://www.gugu3.com/` | xpath | xpath | 是 | `https://www.gugu3.com/index.php/vod/search.html?wd=@keyword` |
| 46 | hfkzm | 1.1 | 5 | `https://hfkzm.com/` | xpath | xpath | 是 | `https://hfkzm.com/search.php?searchword=@keyword` |
| 47 | HZDM | 1.0 | 1 | `https://www.huazidm.com/` | xpath | xpath | 是 | `https://www.huazidm.com/vodsearch/-------------.html?wd=@keyword` |
| 48 | IF | 1.0 | 1 | `https://www.lffun.com/` | xpath | xpath | 是 | `https://www.lffun.com/vodsearch/-------------.html?wd=@keyword` |
| 49 | jzsdm | 1.0 | 4 | `https://www.jzsdm1.com/` | xpath | xpath | 是 | `https://www.jzsdm1.com/index.php/vod/search.html?wd=@keyword` |
| 50 | k8dm | 0.1 | 4 | `https://k8dm.com` | xpath | xpath | 是 | `https://k8dm.com/index.php/vod/search.html?wd=@keyword` |
| 51 | kimani | 0.0.1 | 1 | `https://kimani22.com` | xpath | xpath | 是 | `https://kimani22.com/index.php/vod/search.html?wd=@keyword` |
| 52 | libvio | 0.4 | 4 | `https://www.libvio.cc/` | xpath | xpath | 是 | `https://www.libvio.cc/search/-------------.html?wd=@keyword&submit=` |
| 53 | mandao | 1.3 | 4 | `https://www.mengdao.tv/` | xpath | xpath | 是 | `https://www.mengdao.tv/search.php?searchword=@keyword` |
| 54 | mcy | 1.0 | 2 | `https://www.mcydh.com/` | xpath | xpath | 是 | `https://www.mcydh.com/vodsearch/-------------.html?wd=@keyword` |
| 55 | mengfan | 1.2 | 1 | `https://www.mfan.tv/` | xpath | xpath | 是 | `https://www.mfan.tv/search/?wd=@keyword&submit=` |
| 56 | mifun | 1.0 | 4 | `https://mifun.tw/` | xpath | xpath | 是 | `https://mifun.tw/vodsearch/?wd=@keyword&submit=` |
| 57 | milimili | 1.0 | 8 | `https://milimili.moe` | api | api | 是 | `https://milimili.moe/milimili.platform.v1.PlatformService/SearchVideos` |
| 58 | mitang | 0.0.2 | 1 | `https://www.mitang.tv` | xpath | xpath | 是 | `https://www.mitang.tv/mitang-s/?wd=@keyword` |
| 59 | mitaodm | 1.0 | 1 | `https://www.mitaodm.com/` | xpath | xpath | 是 | `https://www.mitaodm.com/vodsearch.html?wd=@keyword&submit=` |
| 60 | moefan | 1.0 | 4 | `https://www.moefan.cc/` | xpath | xpath | 是 | `https://www.moefan.cc/index.php/vod/search.html?wd=@keyword` |
| 61 | MT | 1.0 | 1 | `https://www.mutean.com/` | xpath | xpath | 是 | `https://www.mutean.com/vodsearch/-------------.html?wd=@keyword` |
| 62 | mwcy | 1.2 | 4 | `https://www.mwcy.net/` | xpath | xpath | 是 | `https://www.mwcy.net/search.html?wd=@keyword` |
| 63 | nekodm | 1.2 | 2 | `https://nekodm.com/` | xpath | xpath | 是 | `https://nekodm.com/search?wd=@keyword` |
| 64 | NT | 1.2 | 1 | `https://www.ntdm8.com/` | xpath | xpath | 是 | `https://www.ntdm8.com/search/-------------.html?wd=@keyword&page=1` |
| 65 | nyafun | 0.0.3 | 3 | `https://www.nyadm.net/` | xpath | xpath | 是 | `https://www.nyadm.net/search.html?wd=@keyword` |
| 66 | omofun | 1.0.1 | 5 | `https://omofun.in/` | xpath | xpath | 是 | `https://omofun.in/vod/search.html?wd=@keyword` |
| 67 | omofun03 | 1.1 | 5 | `https://omofun03.top/` | xpath | xpath | 是 | `https://omofun03.top/vod/search.html?wd=@keyword` |
| 68 | omofunz | 1.0 | 2 | `https://omofunz.com/` | xpath | xpath | 是 | `https://omofunz.com/index.php/vod/search.html?wd=@keyword&submit=` |
| 69 | pekolove | 1.0 | 2 | `https://acg.pekolove.net/` | xpath | xpath | 是 | `https://acg.pekolove.net/?s=@keyword` |
| 70 | qdm | 1.3 | 4 | `https://www.qdm8.cc/` | xpath | xpath | 是 | `https://www.qdm8.cc/index.php?s=vod-search-name&wd=@keyword` |
| 71 | qifun | 2.1 | 7 | `https://www.qifun.cc/` | xpath | xpath | 是 | `https://www.qifun.cc/vodsearch/-------------.html?wd=@keyword` |
| 72 | qimi | 1.2 | 4 | `https://www.qimiqimi.net/` | xpath | xpath | 是 | `https://www.qimiqimi.net/index.php/vod/search.html?wd=@keyword` |
| 73 | qkan9 | 1.0 | 4 | `https://www.qkan9.com/` | xpath | xpath | 是 | `https://www.qkan9.com/index.php/vod/search.html?wd=@keyword` |
| 74 | skr | 0.5 | 4 | `https://skr.skr1.cc:666/` | xpath | xpath | 是 | `https://skr.skr1.cc:666/vodsearch/-------------/?wd=@keyword` |
| 75 | tt776b | 1.0 | 4 | `https://www.tt776b.com/` | xpath | xpath | 是 | `https://www.tt776b.com/search/-------------.html?wd=@keyword&submit=` |
| 76 | WYDM | 1.2 | 4 | `https://www.vdm5.com/` | xpath | xpath | 是 | `https://www.vdm5.com/search_-------------.html?wd=@keyword` |
| 77 | xfdm | 2.1 | 6 | `https://anime.xifanacg.com/` | xpath | xpath | 是 | `https://anime.xifanacg.com/search.html?wd=@keyword` |
| 78 | xiaobao | 0.0.1 | 1 | `https://www.xiaobaotv.app` | xpath | xpath | 是 | `https://www.xiaobaotv.app/vod/search/-------------.html?wd=@keyword` |
| 79 | xiapidm | 1.0 | 1 | `https://xiapidm.com/` | xpath | xpath | 是 | `https://xiapidm.com/xvseabcdefghigklm.html?wd=@keyword` |
| 80 | xigua | 1.0 | 3 | `https://cn.xgcartoon.com/` | xpath | xpath | 是 | `https://cn.xgcartoon.com/search?q=@keyword` |
| 81 | XY | 1.0 | 1 | `https://www.xiyedm.com/` | xpath | xpath | 是 | `https://www.xiyedm.com/search/-------------/?os=pc&wd=@keyword` |
| 82 | yinghua | 1.2 | 4 | `http://www.iyinghua.com/` | xpath | xpath | 是 | `http://www.iyinghua.com/search/@keyword/` |
| 83 | yishijie | 1.1 | 4 | `https://www.dmmiku.com/` | xpath | xpath | 是 | `https://www.dmmiku.com/index.php/vod/search.html?wd=@keyword&submit=` |
| 84 | ylsp | 1.1 | 4 | `https://www.ylys.cc/` | xpath | xpath | 是 | `https://www.ylys.cc/vodsearch/-------------/?wd=@keyword` |
| 85 | ziyedm | 1.2 | 1 | `https://www.ziyedm.com/` | xpath | xpath | 是 | `https://www.ziyedm.com/search/-------------/?wd=@keyword` |
| 86 | zkk79 | 1.0 | 4 | `https://www.zkk79.com/` | xpath | xpath | 是 | `https://www.zkk79.com/search/-------------.html?wd=@keyword` |

## 来源

原清单汇总了 Obsidian 视频接口、TVBox 配置聚合、KazumiRules 和本地连通性探测。

- [gaotianliuyun/gao](https://github.com/gaotianliuyun/gao)
- [qist/tvbox](https://github.com/qist/tvbox)
- [Predidit/KazumiRules](https://github.com/Predidit/KazumiRules)

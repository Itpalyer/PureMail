package com.puremail.core.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import java.util.Locale

enum class ResolvedLanguage {
    ZH,
    EN,
    JA,
    KO,
}

/**
 * PureMail 应用界面语言设置：
 * - SYSTEM：自动跟随系统语言（zh->中文，ja->日语，ko->韩语，其余->英语）
 * - ZH：简体中文
 * - EN：English
 * - JA：日本語
 * - KO：한국어
 */
enum class AppLanguage(
    val labelZh: String,
    val labelEn: String,
    val labelJa: String,
    val labelKo: String,
) {
    SYSTEM("跟随系统", "Follow System", "システムに従う", "시스템 설정 따름"),
    ZH("简体中文", "简体中文", "简体中文", "简体中文"),
    EN("English", "English", "English", "English"),
    JA("日本語", "日本語", "日本語", "日本語"),
    KO("한국어", "한국어", "한국어", "한국어"),
    ;

    fun resolve(): ResolvedLanguage = when (this) {
        SYSTEM -> {
            val lang = Locale.getDefault().language.lowercase()
            when {
                lang.startsWith("zh") -> ResolvedLanguage.ZH
                lang.startsWith("ja") -> ResolvedLanguage.JA
                lang.startsWith("ko") -> ResolvedLanguage.KO
                else -> ResolvedLanguage.EN
            }
        }
        ZH -> ResolvedLanguage.ZH
        EN -> ResolvedLanguage.EN
        JA -> ResolvedLanguage.JA
        KO -> ResolvedLanguage.KO
    }

    fun resolveIsEnglish(): Boolean = resolve() != ResolvedLanguage.ZH

    fun displayName(isEnglish: Boolean): String = if (isEnglish) labelEn else labelZh

    fun displayName(lang: ResolvedLanguage): String = when (lang) {
        ResolvedLanguage.ZH -> labelZh
        ResolvedLanguage.EN -> labelEn
        ResolvedLanguage.JA -> labelJa
        ResolvedLanguage.KO -> labelKo
    }
}

val LocalAppLanguage = compositionLocalOf { ResolvedLanguage.ZH }
val LocalIsEnglish = compositionLocalOf { false }

private data class QuadLang(val en: String, val ja: String, val ko: String)

private object PureMailI18n {
    val dictionary: Map<String, QuadLang> = mapOf(
        // 抽屉与导航
        "全部邮箱" to QuadLang("All Mailboxes", "すべてのメール", "모든 메일함"),
        "编辑" to QuadLang("Edit", "編集", "편집"),
        "邮件文件夹" to QuadLang("Folders", "フォルダー", "폴더"),
        "自建文件夹（全部邮箱）" to QuadLang("Custom Folders (All)", "カスタムフォルダー (すべて)", "사용자 폴더 (전체)"),
        "自建文件夹" to QuadLang("Custom Folders", "カスタムフォルダー", "사용자 폴더"),
        "添加邮箱账号" to QuadLang("Add Email Account", "アカウントを追加", "이메일 계정 추가"),
        "联系人" to QuadLang("Contacts", "連絡先", "연락처"),
        "日历" to QuadLang("Calendar", "カレンダー", "캘린더"),
        "附件中心" to QuadLang("Attachments", "添付ファイル", "첨부파일"),
        "附件" to QuadLang("Attachments", "添付ファイル", "첨부파일"),
        "设置" to QuadLang("Settings", "設定", "설정"),
        // 文件夹名称
        "收件箱" to QuadLang("Inbox", "受信トレイ", "받은편지함"),
        "VIP 收件箱" to QuadLang("VIP Inbox", "VIP受信トレイ", "VIP 받은편지함"),
        "星标邮件" to QuadLang("Starred", "スター付き", "별표 메일"),
        "未读邮件" to QuadLang("Unread", "未読", "읽지 않음"),
        "含附件邮件" to QuadLang("Has Attachments", "添付ファイルあり", "첨부파일 있음"),
        "已发送" to QuadLang("Sent", "送信済み", "보낸편지함"),
        "草稿箱" to QuadLang("Drafts", "下書き", "임시보관함"),
        "归档邮件" to QuadLang("Archive", "アーカイブ", "보관함"),
        "垃圾邮件" to QuadLang("Spam", "迷惑メール", "스팸함"),
        "已删除邮件" to QuadLang("Trash", "ゴミ箱", "휴지통"),
        // 收件箱筛选与列表
        "未读" to QuadLang("Unread", "未読", "읽지 않음"),
        "星标" to QuadLang("Starred", "スター", "별표"),
        "今天" to QuadLang("Today", "今日", "오늘"),
        "昨天" to QuadLang("Yesterday", "昨日", "어제"),
        "更早" to QuadLang("Earlier", "それ以前", "이전"),
        "搜索" to QuadLang("Search", "検索", "검색"),
        "更多" to QuadLang("More", "その他", "더보기"),
        "清空" to QuadLang("Clear", "クリア", "지우기"),
        "搜索发件人、主题或正文摘要" to QuadLang("Search sender, subject or preview", "送信者・件名・本文を検索", "보낸 사람, 제목 또는 내용 검색"),
        "正在同步邮箱邮件…" to QuadLang("Syncing emails…", "メールを同期中…", "메일을 동기화하는 중…"),
        "当前文件夹暂无邮件，向下拉动可悬空刷新" to QuadLang("No emails here. Pull down to refresh.", "メールはありません。下に引いて更新します", "메일이 없습니다. 아래로 당겨 새로고침하세요"),
        "标为已读" to QuadLang("Mark Read", "既読にする", "읽음 표시"),
        "标为未读" to QuadLang("Mark Unread", "未読にする", "읽지 않음"),
        "松手标为已读" to QuadLang("Release to Read", "離して既読", "놓아서 읽음 표시"),
        "松手标为未读" to QuadLang("Release to Unread", "離して未読", "놓아서 읽지 않음"),
        "删除" to QuadLang("Delete", "削除", "삭제"),
        "松手删除" to QuadLang("Release to Delete", "離して削除", "놓아서 삭제"),
        "全选" to QuadLang("Select All", "すべて選択", "모두 선택"),
        "取消全选" to QuadLang("Deselect All", "選択解除", "선택 해제"),
        "按住左侧勾选区上下滑动可连续多选" to QuadLang("Drag along left checkboxes to multi-select", "左のチェック欄を上下にドラッグして連続選択", "왼쪽 체크 영역을 위아래로 드래그해 연속 선택"),
        "标已读" to QuadLang("Read", "既読", "읽음"),
        "标未读" to QuadLang("Unread", "未読", "안 읽음"),
        "取消星标" to QuadLang("Unstar", "スター解除", "별표 해제"),
        "移动" to QuadLang("Move", "移動", "이동"),
        "归档" to QuadLang("Archive", "アーカイブ", "보관"),
        "撤销删除" to QuadLang("Restore", "復元", "복원"),
        "彻底删除" to QuadLang("Delete Forever", "完全に削除", "영구 삭제"),
        "移动到文件夹" to QuadLang("Move to Folder", "フォルダーへ移動", "폴더로 이동"),
        "确认归档邮件" to QuadLang("Confirm Archive", "アーカイブの確認", "보관 확인"),
        "确认删除邮件" to QuadLang("Confirm Delete", "削除の確認", "삭제 확인"),
        "确认彻底删除" to QuadLang("Confirm Permanent Delete", "完全削除の確認", "영구 삭제 확인"),
        "确认删除" to QuadLang("Delete", "削除", "삭제"),
        "确认归档" to QuadLang("Archive", "アーカイブ", "보관"),
        "取消" to QuadLang("Cancel", "キャンセル", "취소"),
        "撤销" to QuadLang("Undo", "元に戻す", "실행 취소"),
        "返回" to QuadLang("Back", "戻る", "뒤로"),
        "关闭" to QuadLang("Close", "閉じる", "닫기"),
        "完成" to QuadLang("Done", "完了", "완료"),
        "保存" to QuadLang("Save", "保存", "저장"),
        "确认" to QuadLang("Confirm", "確認", "확인"),
        // 筛选弹窗
        "筛选邮件" to QuadLang("Filter Emails", "メールを絞り込み", "메일 필터"),
        "重置" to QuadLang("Reset", "リセット", "초기화"),
        "常用" to QuadLang("Common", "よく使う", "자주 사용"),
        "发送方式" to QuadLang("Delivery", "受信方法", "수신 방식"),
        "发给我" to QuadLang("To Me", "自分宛", "나에게"),
        "抄送我" to QuadLang("CC Me", "CC", "참조"),
        "密送我" to QuadLang("BCC Me", "BCC", "숨은참조"),
        "类型" to QuadLang("Type", "種類", "유형"),
        "来自 VIP 联系人" to QuadLang("From VIP Contacts", "VIP連絡先から", "VIP 연락처에서"),
        "日程邀请" to QuadLang("Calendar Invites", "予定の招待", "일정 초대"),
        "邮箱账号" to QuadLang("Accounts", "アカウント", "계정"),
        // 详情页
        "切换回原文" to QuadLang("Show Original", "原文を表示", "원문 보기"),
        "原位翻译邮件" to QuadLang("Translate In-Place", "翻訳する", "번역하기"),
        "切换为浅色阅读" to QuadLang("Light Reading Mode", "ライト表示", "밝은 읽기 모드"),
        "切换为深色护眼阅读" to QuadLang("Dark Reading Mode", "ダーク表示", "어두운 읽기 모드"),
        "恢复至收件箱" to QuadLang("Restore to Inbox", "受信トレイに戻す", "받은편지함으로 복원"),
        "收件人：" to QuadLang("To: ", "宛先: ", "받는 사람: "),
        "抄送：" to QuadLang("CC: ", "CC: ", "참조: "),
        "收起" to QuadLang("Collapse", "折りたたむ", "접기"),
        "详情" to QuadLang("Details", "詳細", "상세"),
        "AI 邮件摘要" to QuadLang("AI Summary", "AI要約", "AI 메일 요약"),
        "正在加载邮件正文…" to QuadLang("Loading email body…", "本文を読み込み中…", "메일 본문을 불러오는 중…"),
        "回复" to QuadLang("Reply", "返信", "답장"),
        "回复全部" to QuadLang("Reply All", "全員に返信", "전체 답장"),
        "转发" to QuadLang("Forward", "転送", "전달"),
        // 写邮件与签名
        "写邮件" to QuadLang("Compose", "新規作成", "메일 쓰기"),
        "发送" to QuadLang("Send", "送信", "보내기"),
        "发件人" to QuadLang("From", "差出人", "보내는 사람"),
        "收件人" to QuadLang("To", "宛先", "받는 사람"),
        "抄送" to QuadLang("CC", "CC", "참조"),
        "密送" to QuadLang("BCC", "BCC", "숨은참조"),
        "主题" to QuadLang("Subject", "件名", "제목"),
        "输入收件人邮箱" to QuadLang("Enter recipient email", "宛先メールアドレスを入力", "받는 사람 이메일 입력"),
        "输入邮件主题" to QuadLang("Enter email subject", "件名を入力", "메일 제목 입력"),
        "撰写邮件正文…" to QuadLang("Write your email…", "本文を入力…", "메일 내용을 입력하세요…"),
        "草稿已自动保存" to QuadLang("Draft saved", "下書きを保存しました", "임시 저장됨"),
        "AI 命名" to QuadLang("AI Subject", "AI件名", "AI 제목"),
        "邮件签名" to QuadLang("Email Signatures", "メール署名", "이메일 서명"),
        "启用签名" to QuadLang("Enable Signature", "署名を有効にする", "서명 사용"),
        "不使用签名" to QuadLang("No Signature", "署名なし", "서명 없음"),
        "预设模板" to QuadLang("Presets", "テンプレート", "프리셋 템플릿"),
        "上传 HTML" to QuadLang("Upload HTML", "HTML読込", "HTML 업로드"),
        "源码 / 文本" to QuadLang("HTML / Text", "ソース / テキスト", "HTML / 텍스트"),
        "实时预览" to QuadLang("Live Preview", "プレビュー", "실시간 미리보기"),
        "添加附件" to QuadLang("Attach", "添付", "첨부"),
        "通讯录" to QuadLang("Contacts", "連絡先", "주소록"),
        // 设置与主题语言
        "账号设置" to QuadLang("Accounts", "アカウント設定", "계정 설정"),
        "邮箱设置" to QuadLang("Mail Settings", "メール設定", "메일 설정"),
        "智能邮件服务" to QuadLang("AI Mail Assistant", "AIメールアシスタント", "AI 메일 도우미"),
        "启用 AI 智能服务" to QuadLang("Enable AI Features", "AI機能を有効にする", "AI 기능 활성화"),
        "开启后可使用 AI 总结、翻译与智能命名；关闭将隐藏全部 AI 入口" to QuadLang(
            "Master switch for AI summary, translation, and subject naming.",
            "オフにすると要約・翻訳・件名生成などすべてのAI機能を非表示にします。",
            "끄면 요약, 번역, 제목 추천 등 모든 AI 기능이 숨겨집니다.",
        ),
        "AI 总结显示" to QuadLang("AI Email Summary", "AIメール要約", "AI 메일 요약 표시"),
        "AI 翻译" to QuadLang("AI Translation", "AI翻訳", "AI 번역"),
        "AI 翻译目标语言" to QuadLang("Translation Target", "翻訳先の言語", "번역 대상 언어"),
        "智能命名" to QuadLang("Smart Subject Naming", "AI件名生成", "스마트 제목 추천"),
        "接入 AI API" to QuadLang("AI API Providers", "AI API設定", "AI API 연동"),
        "外观主题" to QuadLang("Appearance Theme", "外観テーマ", "테마"),
        "应用语言" to QuadLang("Language", "言語", "언어"),
        "选择应用语言" to QuadLang("Select Language", "言語を選択", "언어 선택"),
        "新邮件提醒" to QuadLang("New Mail Alerts", "新着メール通知", "새 메일 알림"),
        "过滤规则" to QuadLang("Filter Rules", "フィルタールール", "필터 규칙"),
        "邮件黑名单" to QuadLang("Blocked Senders", "ブロックリスト", "차단된 발신자"),
        "摘要显示" to QuadLang("Preview Lines", "プレビュー行数", "미리보기 줄 수"),
        "单次刷新拉取数量" to QuadLang("Sync Batch Size", "同期件数", "동기화 개수"),
        "邮件列表显示头像" to QuadLang("Show Sender Avatars", "アバターを表示", "아바타 표시"),
        "邮件聚合模式" to QuadLang("Message Threading", "スレッド表示", "메일 묶기 모드"),
        "检查更新" to QuadLang("Check for Updates", "アップデート確認", "업데이트 확인"),
        "关于" to QuadLang("About", "このアプリについて", "정보"),
        "随系统" to QuadLang("Follow System", "システムに従う", "시스템 설정"),
        "白天" to QuadLang("Light", "ライト", "라이트"),
        "黑夜" to QuadLang("Dark", "ダーク", "다크"),
        "护眼" to QuadLang("Eye Care", "アイケア", "눈 보호"),
        "当前" to QuadLang("Current", "現在", "현재"),
        "已开启" to QuadLang("On", "オン", "켜짐"),
        "已关闭" to QuadLang("Off", "オフ", "꺼짐"),
        "未配置" to QuadLang("None", "未設定", "미설정"),
        "已配置" to QuadLang("Configured", "設定済み", "설정됨"),
        // 添加账号
        "添加账号" to QuadLang("Add Account", "アカウント追加", "계정 추가"),
        "QQ 邮箱" to QuadLang("QQ Mail", "QQメール", "QQ 메일"),
        "网易免费邮" to QuadLang("NetEase Mail", "NetEaseメール", "NetEase 메일"),
        "中国移动 139 邮箱" to QuadLang("China Mobile 139 Mail", "139メール", "139 메일"),
        "Yahoo 邮箱" to QuadLang("Yahoo Mail", "Yahoo!メール", "Yahoo 메일"),
        "Yandex 邮箱" to QuadLang("Yandex Mail", "Yandexメール", "Yandex 메일"),
        "Thunderbird 扫码同步" to QuadLang("Thunderbird QR Sync", "Thunderbird QR同期", "Thunderbird QR 동기화"),
        "扫描桌面端二维码快速导入账号" to QuadLang(
            "Scan desktop QR code to import accounts",
            "PC版のQRコードをスキャンして簡単追加",
            "데스크톱 QR 코드를 스캔하여 빠르게 가져오기",
        ),
        "其他邮箱（IMAP / POP3 / Exchange）" to QuadLang(
            "Other Email (IMAP / POP3 / Exchange)",
            "その他のメール (IMAP / POP3 / Exchange)",
            "기타 이메일 (IMAP / POP3 / Exchange)",
        ),
        // 日历与同步
        "当日日程" to QuadLang("Day Schedule", "今日の予定", "오늘 일정"),
        "全部任务" to QuadLang("All Tasks", "すべてのタスク", "모든 작업"),
        "新建日程 / 任务" to QuadLang("New Event / Task", "予定・タスクを作成", "새 일정 / 작업"),
        "同步手机日历" to QuadLang("Sync Phone Calendar", "端末カレンダー同期", "휴대폰 캘린더 동기화"),
        "Exchange / CalDAV 同步" to QuadLang("Exchange / CalDAV Sync", "Exchange / CalDAV同期", "Exchange / CalDAV 동기화"),
        "今天" to QuadLang("Today", "今日", "오늘"),
        // 附件中心
        "全部" to QuadLang("All", "すべて", "전체"),
        "图片" to QuadLang("Images", "画像", "이미지"),
        "视频" to QuadLang("Videos", "動画", "동영상"),
        "音频" to QuadLang("Audio", "音声", "오디오"),
        "文档" to QuadLang("Documents", "ドキュメント", "문서"),
        "压缩包" to QuadLang("Archives", "アーカイブ", "압축파일"),
    )
}

fun trSync(lang: ResolvedLanguage, zh: String, en: String, ja: String? = null, ko: String? = null): String {
    val entry = PureMailI18n.dictionary[zh]
    return when (lang) {
        ResolvedLanguage.ZH -> zh
        ResolvedLanguage.EN -> entry?.en ?: en
        ResolvedLanguage.JA -> ja ?: entry?.ja ?: en
        ResolvedLanguage.KO -> ko ?: entry?.ko ?: en
    }
}

@Composable
fun tr(zh: String, en: String): String {
    return trSync(LocalAppLanguage.current, zh, en)
}

@Composable
fun tr(zh: String, en: String, ja: String, ko: String): String {
    return trSync(LocalAppLanguage.current, zh, en, ja, ko)
}

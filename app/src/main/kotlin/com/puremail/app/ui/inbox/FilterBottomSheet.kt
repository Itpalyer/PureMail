package com.puremail.app.ui.inbox

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.puremail.core.designsystem.component.FilterPillChip
import com.puremail.core.designsystem.component.PureMailBottomSheet
import com.puremail.core.designsystem.component.PureMailSheetHeader
import com.puremail.core.designsystem.theme.PureMailColors
import com.puremail.core.model.DeliveryType
import com.puremail.core.model.MailAccount
import com.puremail.core.model.MailFilter

/**
 * 多维筛选底部弹窗（1:1 对标参考图 2）：
 * 常用（未读/星标/附件）、发送方式（发给我/抄送我/密送我）、类型（VIP/日程邀请）、邮箱账号。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FilterBottomSheet(
    filter: MailFilter,
    accounts: List<MailAccount>,
    onToggleUnread: () -> Unit,
    onToggleStarred: () -> Unit,
    onToggleAttachment: () -> Unit,
    onToggleDeliveryType: (DeliveryType) -> Unit,
    onToggleVip: () -> Unit,
    onToggleCalendarInvite: () -> Unit,
    onToggleAccount: (Long) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    PureMailBottomSheet(onDismissRequest = onDismiss) {
        PureMailSheetHeader(
            title = "筛选",
            onReset = onReset,
            onClose = onDismiss,
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            FilterSection(title = "常用") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FilterPillChip(
                        label = "未读",
                        selected = filter.onlyUnread,
                        onClick = onToggleUnread,
                        unselectedColor = PureMailColors.ChipUnselectedBg,
                    )
                    FilterPillChip(
                        label = "星标",
                        selected = filter.onlyStarred,
                        onClick = onToggleStarred,
                        unselectedColor = PureMailColors.ChipUnselectedBg,
                    )
                    FilterPillChip(
                        label = "附件",
                        selected = filter.onlyHasAttachment,
                        onClick = onToggleAttachment,
                        unselectedColor = PureMailColors.ChipUnselectedBg,
                    )
                }
            }

            FilterSection(title = "发送方式") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FilterPillChip(
                        label = "发给我",
                        selected = DeliveryType.TO in filter.deliveryTypes,
                        onClick = { onToggleDeliveryType(DeliveryType.TO) },
                        unselectedColor = PureMailColors.ChipUnselectedBg,
                    )
                    FilterPillChip(
                        label = "抄送我",
                        selected = DeliveryType.CC in filter.deliveryTypes,
                        onClick = { onToggleDeliveryType(DeliveryType.CC) },
                        unselectedColor = PureMailColors.ChipUnselectedBg,
                    )
                    FilterPillChip(
                        label = "密送我",
                        selected = DeliveryType.BCC in filter.deliveryTypes,
                        onClick = { onToggleDeliveryType(DeliveryType.BCC) },
                        unselectedColor = PureMailColors.ChipUnselectedBg,
                    )
                }
            }

            FilterSection(title = "类型") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FilterPillChip(
                        label = "来自 VIP 联系人",
                        selected = filter.onlyVipSenders,
                        onClick = onToggleVip,
                        unselectedColor = PureMailColors.ChipUnselectedBg,
                    )
                    FilterPillChip(
                        label = "日程邀请",
                        selected = filter.onlyCalendarInvites,
                        onClick = onToggleCalendarInvite,
                        unselectedColor = PureMailColors.ChipUnselectedBg,
                    )
                }
            }

            FilterSection(title = "邮箱账号") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    accounts.forEach { account ->
                        FilterPillChip(
                            label = account.emailAddress,
                            selected = account.id in filter.selectedAccountIds,
                            onClick = { onToggleAccount(account.id) },
                            unselectedColor = PureMailColors.ChipUnselectedBg,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodySmall,
            color = PureMailColors.TextTertiary,
        )
        Spacer(modifier = Modifier.height(10.dp))
        content()
    }
}

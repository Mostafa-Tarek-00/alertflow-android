package io.github.mostafatarek00.alertflow.helpers

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.mostafatarek00.alertflow.R
import io.github.mostafatarek00.alertflow.domain.plugin.RuleTemplate
import io.github.mostafatarek00.alertflow.domain.plugin.TemplateCategory

/**
 * Maps pure-domain [RuleTemplate.templateId] keys to localized English/Arabic titles & descriptions.
 */
object TemplateDisplayHelper {

    @Composable
    fun title(template: RuleTemplate): String = when (template.templateId) {
        "pair-sim1-signal" -> stringResource(R.string.tpl_sim1_pair_title)
        "sim1-cell-and-vowifi-lost" -> stringResource(R.string.tpl_sim1_cell_vowifi_title)
        "sim1-volte-inactive" -> stringResource(R.string.tpl_sim1_volte_title)
        "sim1-all-three-active" -> stringResource(R.string.tpl_sim1_all_active_title)
        "sim2-signal-lost" -> stringResource(R.string.tpl_sim2_lost_title)
        "battery-low-20" -> stringResource(R.string.tpl_bat_low_title)
        "battery-charged-80" -> stringResource(R.string.tpl_bat_80_title)
        "battery-full-100" -> stringResource(R.string.tpl_bat_100_title)
        "battery-overheat-42" -> stringResource(R.string.tpl_bat_temp_title)
        "vip-whatsapp-ring" -> stringResource(R.string.tpl_vip_app_title)
        "bluetooth-disconnected" -> stringResource(R.string.tpl_bt_disc_title)
        else -> template.title
    }

    @Composable
    fun description(template: RuleTemplate): String = when (template.templateId) {
        "pair-sim1-signal" -> stringResource(R.string.tpl_sim1_pair_desc)
        "sim1-cell-and-vowifi-lost" -> stringResource(R.string.tpl_sim1_cell_vowifi_desc)
        "sim1-volte-inactive" -> stringResource(R.string.tpl_sim1_volte_desc)
        "sim1-all-three-active" -> stringResource(R.string.tpl_sim1_all_active_desc)
        "sim2-signal-lost" -> stringResource(R.string.tpl_sim2_lost_desc)
        "battery-low-20" -> stringResource(R.string.tpl_bat_low_desc)
        "battery-charged-80" -> stringResource(R.string.tpl_bat_80_desc)
        "battery-full-100" -> stringResource(R.string.tpl_bat_100_desc)
        "battery-overheat-42" -> stringResource(R.string.tpl_bat_temp_desc)
        "vip-whatsapp-ring" -> stringResource(R.string.tpl_vip_app_desc)
        "bluetooth-disconnected" -> stringResource(R.string.tpl_bt_disc_desc)
        else -> template.description
    }

    @Composable
    fun categoryTitle(category: TemplateCategory): String = when (category) {
        TemplateCategory.BATTERY -> stringResource(R.string.category_battery)
        TemplateCategory.NETWORK -> stringResource(R.string.category_network)
        TemplateCategory.PHONE_AND_APPS -> stringResource(R.string.category_phone_apps)
    }
}

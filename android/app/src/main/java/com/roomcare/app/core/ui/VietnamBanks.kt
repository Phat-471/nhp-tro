package com.roomcare.app.core.ui

data class VietnamBank(
    val shortName: String,
    val fullName: String,
    val bin: String
)

object VietnamBanks {
    val all: List<VietnamBank> = listOf(
        VietnamBank("Vietcombank", "NH TMCP Ngoại thương Việt Nam (VCB)", "970436"),
        VietnamBank("Techcombank", "NH TMCP Kỹ thương Việt Nam (TCB)", "970407"),
        VietnamBank("MBBank", "NH TMCP Quân đội (MB)", "970422"),
        VietnamBank("BIDV", "NH TMCP Đầu tư và Phát triển Việt Nam", "970418"),
        VietnamBank("VietinBank", "NH TMCP Công thương Việt Nam (CTG)", "970415"),
        VietnamBank("Agribank", "NH Nông nghiệp và Phát triển Nông thôn", "970405"),
        VietnamBank("ACB", "NH TMCP Á Châu", "970416"),
        VietnamBank("VPBank", "NH TMCP Việt Nam Thịnh Vượng", "970432"),
        VietnamBank("TPBank", "NH TMCP Tiên Phong", "970423"),
        VietnamBank("Sacombank", "NH TMCP Sài Gòn Thương Tín (STB)", "970403"),
        VietnamBank("VIB", "NH TMCP Quốc tế Việt Nam", "970441"),
        VietnamBank("HDBank", "NH TMCP Phát triển TP.HCM", "970437"),
        VietnamBank("SHB", "NH TMCP Sài Gòn - Hà Nội", "970443"),
        VietnamBank("OCB", "NH TMCP Phương Đông", "970448"),
        VietnamBank("MSB", "NH TMCP Hàng Hải Việt Nam", "970426"),
        VietnamBank("SeABank", "NH TMCP Đông Nam Á", "970440"),
        VietnamBank("LPBank", "NH TMCP Lộc Phát Việt Nam", "970449"),
        VietnamBank("Eximbank", "NH TMCP Xuất Nhập khẩu Việt Nam", "970431"),
        VietnamBank("Nam A Bank", "NH TMCP Nam Á", "970428"),
        VietnamBank("ABBANK", "NH TMCP An Bình", "970425"),
        VietnamBank("Bac A Bank", "NH TMCP Bắc Á", "970409"),
        VietnamBank("Cake by VPBank", "Ngân hàng số Cake", "546034"),
        VietnamBank("Timo", "Ngân hàng số Timo by BVBank", "963388")
    )

    fun findByBin(bin: String): VietnamBank? {
        return all.firstOrNull { it.bin == bin.trim() }
    }
}

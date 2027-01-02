package com.kanzakiaten.revolver

// 銃の構えのときだけ音量ボタンを撃鉄・引き金にする
object GunControl {
    @Volatile var active = false
    var onCock: (() -> Unit)? = null
    var onFire: (() -> Unit)? = null
    // 連射のとき: 押した(true)・離した(false)
    @Volatile var auto = false
    var onAuto: ((Boolean) -> Unit)? = null
}

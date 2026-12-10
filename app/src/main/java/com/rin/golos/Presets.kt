package com.rin.golos

object Presets {
    val CATS = listOf("Страшные", "Весёлые", "Грустные", "Роботы", "Пришельцы", "Хриплые", "Радио", "Студия")

    val ALL: List<Preset> = listOf(
        // ---------- 0. СТРАШНЫЕ (20) ----------
        Preset("Монстр", 0, semis = -8f, drive = 2.5f, lp = 3000f, reverb = 0.25f, noise = 0.05f),
        Preset("Демон", 0, semis = -11f, ringHz = 40f, ringMix = 0.25f, drive = 2f, reverb = 0.35f, lp = 3500f),
        Preset("Оборотень", 0, semis = -6f, drive = 3f, noise = 0.25f, vibMs = 0.4f, vibHz = 9f, lp = 3800f, reverb = 0.15f),
        Preset("Призрак", 0, semis = 3f, vibMs = 1.2f, vibHz = 4f, reverb = 0.8f, echoMs = 260, echoFb = 0.45f, echoMix = 0.35f, hp = 300f),
        Preset("Зомби", 0, semis = -5f, vibMs = 0.7f, vibHz = 3f, bits = 8, lp = 2600f, noise = 0.15f, reverb = 0.2f),
        Preset("Вампир", 0, semis = -3f, reverb = 0.55f, chorus = 0.4f, hp = 120f, echoMs = 180, echoFb = 0.3f, echoMix = 0.2f),
        Preset("Тёмный властелин", 0, semis = -12f, reverb = 0.5f, drive = 1.2f, lp = 4000f, echoMs = 120, echoFb = 0.3f, echoMix = 0.2f),
        Preset("Привидение в замке", 0, semis = 1f, reverb = 0.9f, echoMs = 380, echoFb = 0.55f, echoMix = 0.45f, vibMs = 1.5f, vibHz = 3.5f, hp = 250f),
        Preset("Голос из ада", 0, semis = -14f, ringHz = 30f, ringMix = 0.3f, drive = 3.5f, reverb = 0.4f, lp = 2800f),
        Preset("Могильщик", 0, semis = -7f, lp = 2200f, reverb = 0.4f, noise = 0.1f, trem = 0.15f, tremHz = 2f),
        Preset("Ведьма", 0, semis = 4f, vibMs = 1f, vibHz = 6.5f, noise = 0.15f, chorus = 0.3f, reverb = 0.3f),
        Preset("Жуткий клоун", 0, semis = 2f, vibMs = 1.2f, vibHz = 7f, drive = 1.5f, bits = 10, reverb = 0.3f, echoMs = 140, echoFb = 0.35f, echoMix = 0.25f),
        Preset("Проклятая кукла", 0, semis = 7f, bits = 9, down = 2, vibMs = 0.6f, vibHz = 5f, hp = 400f, reverb = 0.35f),
        Preset("Чудовище из бездны", 0, semis = -16f, drive = 2f, lp = 1800f, reverb = 0.6f, noise = 0.1f),
        Preset("Нежить", 0, semis = -4f, ringHz = 55f, ringMix = 0.2f, noise = 0.2f, reverb = 0.4f, lp = 3200f),
        Preset("Шёпот в темноте", 0, hp = 900f, noise = 0.6f, reverb = 0.6f, trem = 0.2f, tremHz = 6f),
        Preset("Дракон", 0, semis = -13f, drive = 2.8f, reverb = 0.45f, echoMs = 90, echoFb = 0.3f, echoMix = 0.2f, lp = 2500f),
        Preset("Тролль", 0, semis = -9f, drive = 1.8f, noise = 0.2f, lp = 2400f, vibMs = 0.3f, vibHz = 4f),
        Preset("Хоррор-голос", 0, semis = -2f, vibMs = 0.9f, vibHz = 8f, flange = 0.6f, reverb = 0.5f, hp = 150f),
        Preset("Кошмар", 0, semis = -6f, ringHz = 70f, ringMix = 0.3f, echoMs = 220, echoFb = 0.5f, echoMix = 0.4f, reverb = 0.5f, lp = 3000f),

        // ---------- 1. ВЕСЁЛЫЕ (18) ----------
        Preset("Бурундук", 1, semis = 9f, hp = 200f),
        Preset("Гелиевый шарик", 1, semis = 12f, hp = 300f, lp = 7000f),
        Preset("Мультяшка", 1, semis = 6f, vibMs = 0.3f, vibHz = 7f, chorus = 0.2f),
        Preset("Мышонок", 1, semis = 10f, hp = 400f, chorus = 0.25f),
        Preset("Гном", 1, semis = 4f, drive = 0.4f, lp = 5000f),
        Preset("Великан-добряк", 1, semis = -5f, reverb = 0.15f, chorus = 0.2f),
        Preset("Подвыпивший", 1, semis = -1f, vibMs = 2.5f, vibHz = 1.5f, trem = 0.25f, tremHz = 1.2f, lp = 4500f),
        Preset("Попугай", 1, semis = 5f, vibMs = 0.8f, vibHz = 11f, hp = 250f),
        Preset("Утёнок", 1, semis = 8f, ringHz = 90f, ringMix = 0.15f, hp = 300f),
        Preset("Дрожащий от страха", 1, vibMs = 1f, vibHz = 14f, trem = 0.3f, tremHz = 14f),
        Preset("Весёлый эльф", 1, semis = 7f, chorus = 0.5f, reverb = 0.2f, hp = 200f),
        Preset("Малыш", 1, semis = 8f, vibMs = 0.4f, vibHz = 5f, lp = 6500f, hp = 250f),
        Preset("Толстяк", 1, semis = -4f, lp = 3200f, drive = 0.5f),
        Preset("Кукла", 1, semis = 6f, hp = 300f, chorus = 0.3f, reverb = 0.15f),
        Preset("Бульдог", 1, semis = -7f, drive = 1.5f, noise = 0.15f, lp = 3000f),
        Preset("Эхо в горах", 1, echoMs = 450, echoFb = 0.5f, echoMix = 0.5f, reverb = 0.4f),
        Preset("Супергерой", 1, semis = -3f, drive = 0.8f, reverb = 0.25f, echoMs = 80, echoFb = 0.2f, echoMix = 0.15f),
        Preset("Старушка", 1, semis = 3f, vibMs = 1.2f, vibHz = 5.5f, hp = 250f, lp = 4500f),

        // ---------- 2. ГРУСТНЫЕ (12) ----------
        Preset("Печальный", 2, semis = -2f, lp = 3500f, reverb = 0.5f, vibMs = 0.8f, vibHz = 4.5f),
        Preset("Плачущий", 2, semis = 1f, vibMs = 1.8f, vibHz = 6f, lp = 4000f, reverb = 0.4f),
        Preset("Одинокий", 2, lp = 3000f, reverb = 0.7f, echoMs = 300, echoFb = 0.35f, echoMix = 0.25f),
        Preset("Уставший", 2, semis = -3f, lp = 2800f, trem = 0.1f, tremHz = 1.5f, reverb = 0.3f),
        Preset("Воспоминание", 2, lp = 2500f, hp = 200f, reverb = 0.6f, echoMs = 400, echoFb = 0.4f, echoMix = 0.3f, bits = 11),
        Preset("Ностальгия", 2, semis = -1f, bits = 10, down = 3, lp = 3000f, reverb = 0.4f, vibMs = 0.5f, vibHz = 1f),
        Preset("Дождливый вечер", 2, lp = 2200f, reverb = 0.65f, noise = 0.08f),
        Preset("Слеза", 2, semis = 2f, vibMs = 1.4f, vibHz = 5.5f, reverb = 0.5f, hp = 250f),
        Preset("Грусть старика", 2, semis = -4f, vibMs = 1.5f, vibHz = 4f, lp = 2800f, noise = 0.12f, reverb = 0.3f),
        Preset("Шёпот печали", 2, hp = 600f, noise = 0.35f, reverb = 0.55f, lp = 5000f),
        Preset("Прощание", 2, semis = -1f, reverb = 0.85f, echoMs = 500, echoFb = 0.45f, echoMix = 0.35f, lp = 3200f),
        Preset("Меланхолия", 2, chorus = 0.3f, reverb = 0.6f, lp = 3500f, vibMs = 0.6f, vibHz = 3f),

        // ---------- 3. РОБОТЫ (14) ----------
        Preset("Классический робот", 3, ringHz = 80f, ringMix = 0.9f, lp = 5000f),
        Preset("Мегаробот", 3, semis = -4f, ringHz = 30f, ringMix = 0.8f, flange = 0.5f),
        Preset("Андроид", 3, ringHz = 150f, ringMix = 0.5f, chorus = 0.2f, hp = 150f),
        Preset("Кибер-солдат", 3, semis = -2f, ringHz = 60f, ringMix = 0.6f, bits = 8, lp = 4000f),
        Preset("Терминатор", 3, semis = -5f, ringHz = 45f, ringMix = 0.5f, drive = 1.5f, reverb = 0.15f, lp = 3500f),
        Preset("Компьютер", 3, bits = 6, down = 4, ringHz = 200f, ringMix = 0.3f, lp = 4500f),
        Preset("Дроид", 3, semis = 4f, ringHz = 120f, ringMix = 0.7f, bits = 9, hp = 300f),
        Preset("Железный голос", 3, semis = -3f, ringHz = 100f, ringMix = 0.6f, flange = 0.4f, reverb = 0.1f),
        Preset("Синтезатор речи", 3, bits = 5, down = 6, lp = 3800f),
        Preset("Старый робот", 3, semis = -2f, bits = 7, down = 3, ringHz = 70f, ringMix = 0.6f, noise = 0.1f, hp = 200f),
        Preset("Нейросеть", 3, ringHz = 250f, ringMix = 0.4f, chorus = 0.5f, flange = 0.3f),
        Preset("Стальной великан", 3, semis = -9f, ringHz = 35f, ringMix = 0.7f, drive = 1.5f, reverb = 0.3f),
        Preset("Радиоробот", 3, ringHz = 110f, ringMix = 0.5f, hp = 400f, lp = 3000f, bits = 9),
        Preset("Голос ИИ", 3, flange = 0.4f, chorus = 0.4f, ringHz = 180f, ringMix = 0.2f, reverb = 0.3f),

        // ---------- 4. ПРИШЕЛЬЦЫ (12) ----------
        Preset("Инопланетянин", 4, semis = 5f, ringHz = 70f, ringMix = 0.5f, vibMs = 1f, vibHz = 12f, reverb = 0.3f),
        Preset("Марсианин", 4, semis = 3f, ringHz = 140f, ringMix = 0.6f, flange = 0.5f, reverb = 0.2f),
        Preset("Космический гость", 4, semis = 2f, flange = 0.7f, chorus = 0.5f, reverb = 0.5f, echoMs = 220, echoFb = 0.4f, echoMix = 0.25f),
        Preset("Тёмная планета", 4, semis = -7f, ringHz = 55f, ringMix = 0.5f, flange = 0.5f, reverb = 0.5f),
        Preset("Пришелец-насекомое", 4, semis = 8f, ringHz = 190f, ringMix = 0.5f, vibMs = 0.6f, vibHz = 20f, hp = 400f),
        Preset("Голос НЛО", 4, semis = 4f, vibMs = 2f, vibHz = 8f, ringHz = 100f, ringMix = 0.35f, reverb = 0.6f, echoMs = 300, echoFb = 0.5f, echoMix = 0.4f),
        Preset("Галактика", 4, chorus = 0.8f, flange = 0.5f, reverb = 0.75f),
        Preset("Лунный житель", 4, semis = 2f, lp = 3000f, reverb = 0.6f, vibMs = 0.8f, vibHz = 5f, echoMs = 350, echoFb = 0.4f, echoMix = 0.3f),
        Preset("Слизняк с Венеры", 4, semis = -6f, vibMs = 1.8f, vibHz = 7f, ringHz = 25f, ringMix = 0.5f, lp = 2800f),
        Preset("Космический монстр", 4, semis = -10f, ringHz = 28f, ringMix = 0.6f, flange = 0.6f, drive = 1.5f, reverb = 0.4f),
        Preset("Кристальный пришелец", 4, semis = 9f, ringHz = 300f, ringMix = 0.3f, chorus = 0.6f, reverb = 0.5f, hp = 300f),
        Preset("Мозг пришельцев", 4, semis = 1f, ringHz = 60f, ringMix = 0.4f, vibMs = 1.5f, vibHz = 3f, flange = 0.4f, reverb = 0.55f),

        // ---------- 5. ХРИПЛЫЕ И ГРУБЫЕ (10) ----------
        Preset("Хриплый мужчина", 5, semis = -3f, noise = 0.3f, drive = 2f, lp = 3800f, hp = 80f),
        Preset("Прокуренный", 5, semis = -4f, noise = 0.4f, drive = 2.5f, lp = 3200f),
        Preset("Старый пират", 5, semis = -5f, noise = 0.3f, drive = 1.8f, vibMs = 0.5f, vibHz = 4f, lp = 3500f),
        Preset("Бандит", 5, semis = -6f, drive = 2.5f, noise = 0.2f, lp = 3600f, reverb = 0.1f),
        Preset("Рокер-хрипун", 5, semis = -2f, drive = 3.5f, noise = 0.25f, hp = 100f, lp = 5500f),
        Preset("Простуженный", 5, semis = -1f, noise = 0.35f, lp = 2600f, hp = 200f, drive = 0.8f),
        Preset("Охрипший певец", 5, noise = 0.3f, drive = 1.5f, reverb = 0.25f),
        Preset("Суровый воин", 5, semis = -7f, drive = 2f, noise = 0.15f, lp = 3000f, reverb = 0.2f),
        Preset("Кузнец", 5, semis = -8f, drive = 2.2f, noise = 0.2f, lp = 2800f),
        Preset("Басовитый старик", 5, semis = -9f, noise = 0.25f, lp = 2600f, vibMs = 0.6f, vibHz = 4f),

        // ---------- 6. РАДИО И ЭФИР (7) ----------
        Preset("Старое радио", 6, hp = 500f, lp = 3200f, noise = 0.25f, drive = 1.2f),
        Preset("Телефон", 6, hp = 400f, lp = 2800f, bits = 10, drive = 0.8f),
        Preset("Рация", 6, hp = 450f, lp = 2600f, noise = 0.3f, bits = 9, drive = 1.5f),
        Preset("Громкоговоритель", 6, hp = 350f, lp = 3500f, drive = 2f, echoMs = 160, echoFb = 0.35f, echoMix = 0.35f),
        Preset("Радиоведущий", 6, semis = -2f, hp = 90f, drive = 0.6f, reverb = 0.12f),
        Preset("Патефон", 6, hp = 300f, lp = 2800f, bits = 9, noise = 0.35f, vibMs = 0.6f, vibHz = 1.5f),
        Preset("Подводный", 6, lp = 900f, vibMs = 2f, vibHz = 2.5f, reverb = 0.5f, chorus = 0.4f),

        // ---------- 7. СТУДИЯ (7) ----------
        Preset("Студийный блеск", 7, hp = 90f, chorus = 0.25f, reverb = 0.25f, drive = 0.3f),
        Preset("Концертный зал", 7, reverb = 0.85f, hp = 100f),
        Preset("Дуэт", 7, chorus = 0.8f, reverb = 0.2f),
        Preset("Тёплый бархат", 7, semis = -1f, lp = 5000f, reverb = 0.2f, chorus = 0.15f),
        Preset("Стадион", 7, reverb = 0.6f, echoMs = 260, echoFb = 0.4f, echoMix = 0.35f, hp = 100f),
        Preset("Ангельский хор", 7, chorus = 0.9f, reverb = 0.7f, hp = 150f),
        Preset("Широкий вокал", 7, chorus = 0.6f, flange = 0.2f, reverb = 0.3f)
    )
}

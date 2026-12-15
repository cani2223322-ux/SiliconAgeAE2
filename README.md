# Silicon Age: AE2 + EC2 Compatibility

![Minecraft 1.7.10](https://img.shields.io/badge/Minecraft-1.7.10-green) ![Forge 10.13.4.1614](https://img.shields.io/badge/Forge-10.13.4.1614-orange) ![Status: beta](https://img.shields.io/badge/status-beta-blue)

**[Русский](#русский) | [English](#english)**

---

## Русский

Аддон к моду [Silicon Age](https://github.com/cani2223322-ux/SiliconAge) для Minecraft 1.7.10: полная интеграция машин, многоблочных заводов, мостов, жидкостей и газов Silicon Age с Applied Energistics 2 и Extra Cells 2.

> **Бета-версия `0.1.50-beta` (первый публичный пре-релиз).**

### Основные возможности

- **Шаблон с жидкостями и Кодировщик шаблонов с жидкостями** — запись рецептов машин Silicon Age (включая плавильни и Компрессор материи), кастомный режим для сторонних машин, переключение вариантов OreDictionary с памятью в NBT, множитель до `x16`, автоматическая поддержка рецептов только из жидкостей и страница NEI.
- **Улучшенный МЭ-интерфейс шаблонов (блок и плоская панель на кабель)** — 36 слотов под шаблоны, точная подача предметов, газов и жидкостей из МЭ-сети, автосбор готовой продукции и побочек, автоматический контроль/дозаказ инструментов и форм (с защитой от рекурсии), повтор при браке, автопереключение режимов Компрессора материи (жидкость / капсулы) и автоперерегистрация шаблонов после перезагрузки мира.
- **МЭ-шлюз завода и МЭ-мультиконтроллер** — интеграция всех заводов Silicon Age (переработка руд обычная и улучшенная с поддержкой дроблёных/очищенных руд, химия, электроника с EUV-масками и подвозом кристаллов) и **Наземного / Космического моста**. Полноэкранный интерфейс мультиконтроллера с группировкой по типам, переименованием, режимами распределения «Равномерно / По очереди», универсальным тумблером автокрафта сырья/жидкостей/инструментов, защитой от дублирования заказов в CPU AE2 и отменой зависших заказов.
- **МЭ-жидкостный терминал и МЭ-терминал интерфейсов** — панельные терминалы на кабель: карточки жидкостей с автокрафтом и инспектором, единый терминал улучшенных и обычных интерфейсов AE2.
- **МЭ-жидкостные ячейки хранения** — ёмкие ячейки `256K / 1M / 4M / 16M` и моноячейки `MONO 16K / 1M`.
- **32-канальный Улучшенный МЭ-умный кабель** — укладывается в общие кондуит-бандлы Silicon Age, автоматически и бесшовно стыкуется напрямую с шинами, терминалами и панелями AE2/EC2 без `StackOverflowError` на рестарте чанков.
- **МЭ-утилизатор жидкостей** — до `200 B/s`, лимит, кнопка запуска, построчный авторежим и вкладка в мультиконтроллере.
- **МЭ-квантовый мультитул** — совмещает сетевой инструмент AE2 и квантовый ключ Silicon Age с зарядкой от IC2-брони/ранца.
- **Совместимость с Extra Cells 2** — корректный учёт жидкостей при работе жидкостных шин хранения EC2 с баками Silicon Age.

**Требования:** Minecraft 1.7.10, Forge 10.13.4.1614, [Silicon Age](https://github.com/cani2223322-ux/SiliconAge) (`0.2.7+`), Applied Energistics 2 (`rv3-beta-6`), Extra Cells 2 (для жидкостного хранения).

---

## English

An addon for [Silicon Age](https://github.com/cani2223322-ux/SiliconAge) (Minecraft 1.7.10) providing deep Applied Energistics 2 and Extra Cells 2 integration for Silicon Age machines, multiblock plants, bridges, gases, and fluids.

> **Beta `0.1.50-beta` (first public pre-release).**

### Key Features

- **Fluid Pattern & Fluid Pattern Encoder** — encodes Silicon Age machine recipes (including smelters and the Matter Compressor), custom foreign-machine mode, OreDictionary variant switcher with NBT memory, up to `x16` multiplier, fluid-only pattern support, and NEI integration.
- **Improved ME Pattern Interface (block & cable panel)** — 36 pattern slots, exact item + gas/fluid delivery from ME storage, automatic output and by-product collection, tool/mold monitoring & autocrafting with recursion protection, defect retry, automatic Matter Compressor mode switching (liquid/capsules), and automatic pattern re-registration on world reload.
- **ME Factory Gateway & ME Multicontroller** — full support for all Silicon Age plants (ordinary & improved ore processing including crushed/purified ores, chemical plants, electronics plants with EUV masks & die feeding) plus **Ground / Space Bridges**. Full-screen grouped UI, factory renaming, Even / Sequential scheduling, universal raw/fluid/tool autocraft toggle, AE2 CPU duplicate-order protection, and orphaned-order cancellation.
- **ME Fluid Terminal & Improved Interface Terminal** — cable-mounted terminals for fluid inspection/autocrafting and unified pattern interface management (both SiliconAgeAE2 and vanilla AE2 interfaces).
- **High-Capacity ME Fluid Storage Cells** — `256K / 1M / 4M / 16M` cells and `MONO 16K / 1M` single-fluid cells.
- **32-Channel Improved ME Smart Cable** — fits inside shared Silicon Age conduit bundles and connects seamlessly to bare AE2/EC2 buses and terminals with restart-safe chunk loading.
- **ME Disposal Tank** — up to `200 B/s` fluid disposal with draft limits, Start button, per-row Auto mode, and multicontroller tab.
- **ME Quantum Multitool** — combines the AE2 Network Tool and Silicon Age Quantum Wrench with IC2 armor/pack charging support.
- **Extra Cells 2 Storage Bus Fix** — accurate fluid accounting on Silicon Age tanks via EC2 fluid storage buses.

**Requirements:** Minecraft 1.7.10, Forge 10.13.4.1614, [Silicon Age](https://github.com/cani2223322-ux/SiliconAge) (`0.2.7+`), Applied Energistics 2 (`rv3-beta-6`), Extra Cells 2 (for fluid storage).

## License

© 2026 Aleksandr. See [LICENSE](LICENSE).

# Silicon Age: AE2 + EC2 Compatibility

![Minecraft 1.7.10](https://img.shields.io/badge/Minecraft-1.7.10-green) ![Forge 10.13.4.1614](https://img.shields.io/badge/Forge-10.13.4.1614-orange) ![Status: alpha](https://img.shields.io/badge/status-alpha-orange)

**[Русский](#русский) | [English](#english)**

---

## Русский

Аддон к моду [Silicon Age](https://github.com/cani2223322-ux/SiliconAge) для Minecraft 1.7.10: автокрафт Applied Energistics 2 для машин Silicon Age, которым нужны газы и жидкости.

Шаблон AE2 хранит только предметы, поэтому машину с водородом или аргоном через обычный МЭ-интерфейс не автоматизировать. Аддон добавляет:

- **Шаблон с жидкостями** — предметы, газы и жидкости в точном количестве (mB) и результат.
- **Кодировщик шаблонов с жидкостями** — выбираете машину Silicon Age и её рецепт, множитель (до ×16) — шаблон пишется сам. Инструменты (алмазная проволока, фотошаблон…) в шаблон не входят: они остаются в машине.
- **Улучшенный МЭ-интерфейс шаблонов** — по заданию AE2 берёт газы и жидкости из жидкостного хранилища (Extra Cells 2) и отдаёт соседней машине вместе с предметами. Не хватает жидкости — задание ждёт, а в окне видно, чего нет.

Улучшенный МЭ-интерфейс сам забирает результаты своих заданий из машины.

**МЭ-шлюз завода.** Поставьте его рядом с заводом и подключите к МЭ-сети. У обычного завода переработки положите образцы разрешённых руд в одну из 27 ячеек шлюза. ПКМ убирает образец. При пустом списке подвоз руды не работает, а готовое по-прежнему выгружается в МЭ. Улучшенный завод переработки и заводы электроники принимают МЭ-заказы на свои фиксированные изделия. Химические заводы по-прежнему принимают заказы на жидкости. Для жидкостей и сетевого подвоза жидких реагентов нужен Extra Cells 2.

**Нужно:** Silicon Age, Applied Energistics 2 rv3-beta-6, для хранения жидкостей — Extra Cells 2.

> ⚠️ **Альфа-версия 0.1.7.**

## English

An addon to [Silicon Age](https://github.com/cani2223322-ux/SiliconAge) for Minecraft 1.7.10: Applied Energistics 2 autocrafting for Silicon Age machines that take gases and fluids.

- **Fluid Pattern** — items, gases and fluids in exact mB, and the result.
- **Fluid Pattern Encoder** — pick a Silicon Age machine and its recipe, a multiplier (up to ×16), and the pattern is written. Tools (diamond wire, photomask…) are not in the pattern: they stay in the machine.
- **Improved ME Pattern Interface** — on an AE2 job it takes the gases and fluids from the fluid storage (Extra Cells 2) and hands them to the machine next to it with the items. While a fluid is short the job waits, and the screen shows what is missing.

**Requires:** Silicon Age, Applied Energistics 2 rv3-beta-6, Extra Cells 2 for fluid storage.

**ME Factory Gateway.** Place it next to a plant and connect it to ME. On the ordinary ore processing plant, put ore samples into the gateway's filter slots to allow them; right-click to clear a slot. An empty list stops ore deliveries, while outputs still enter ME. The improved ore processing plant and both electronics plants offer ME orders for their fixed products. The chemical plants still take fluid orders. Extra Cells 2 is required for fluid storage and feeding fluids from ME.

## МЭ-мультиконтроллер заводов

Подключите мультиконтроллер и шлюзы улучшенных заводов к одной МЭ-сети. Возьмите карту памяти AE2, нажмите Shift + ПКМ по мультиконтроллеру и затем ПКМ по каждому шлюзу. Во вкладке «Заказы» задайте общий запас в строке изделия. Shift меняет его с шагом 10. Во вкладке «Заводы» выберите шлюз, чтобы увидеть доступные линии и причины остановки.

После разрыва сети завод хранит номер партии и готовые слитки до восстановления связи. После объединения двух сетей откройте нужный основной контроллер, выберите целевые запасы и подтвердите объединение. Для работы групп требуется ядро SiliconAge с учётом партий.

## License

© 2026 Aleksandr. See [LICENSE](LICENSE).

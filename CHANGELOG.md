# Changelog / Журнал изменений — Silicon Age: AE2 + EC2 Compatibility

Изменения, которые ещё не вышли в релизе, копятся в разделе «Не выпущено»; при следующем релизе он станет его описанием.
Changes not yet released collect under "Unreleased"; at the next release it becomes its notes.

## Не выпущено / Unreleased — готовится 0.1.0-alpha

### Русский
- Первая версия аддона: Шаблон с жидкостями, Кодировщик шаблонов с жидкостями (рецепты машин Silicon Age, множитель до ×16, инструменты остаются в машине) и Улучшенный МЭ-интерфейс шаблонов (газы и жидкости в точном количестве из жидкостного хранилища Extra Cells, задание ждёт, пока жидкости не хватает).
- Брак в машинах больше не вешает задание AE2: если прогон вышел браком, интерфейс сам берёт из сети ингредиенты одного прогона (предметы и газы) и отправляет их снова. Пока их нет — в окне «Брак: жду ингредиенты на повтор». Нужна версия Silicon Age с счётчиком прогонов машины.
- Новый вид в стиле AE2: Улучшенный МЭ-интерфейс шаблонов — 36 слотов под шаблоны (пустые с бледным силуэтом), экран статуса встроен в панель, рядом шкала жидкости к отправке. Кодировщик — большое окно: слева список всех машин с поиском, в центре рецепты с поиском (по результату, ингредиентам и жидкостям), справа слоты, множитель, «Записать» и раскладка выбранного рецепта. Новая иконка Шаблона с жидкостями.

### English
- The addon's first version: the Fluid Pattern, the Fluid Pattern Encoder (Silicon Age machine recipes, a multiplier up to x16, tools stay in the machine) and the Improved ME Pattern Interface (gases and fluids in exact amounts from Extra Cells' fluid storage; a job waits while a fluid is short).
- A defect in a machine no longer hangs the AE2 job: when a run comes out as scrap, the interface takes one run's ingredients (items and gases) from the network and sends them again. While they are missing the screen says "Defect: waiting for ingredients to re-send". Needs a Silicon Age build with the machine's run counter.
- A new AE2-style look: the Improved ME Pattern Interface has 36 pattern slots (empty ones show a faint outline), the status screen set into the panel and a gauge of the fluid still to send. The Encoder is a large window: every machine in a list on the left with a search, its recipes in the middle with a search (by output, ingredients and fluids), the slots, multiplier, Encode and the picked recipe's layout on the right. A new Fluid Pattern icon.

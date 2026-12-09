# Changelog / Журнал изменений — Silicon Age: AE2 + EC2 Compatibility

Изменения, которые ещё не вышли в релизе, копятся в разделе «Не выпущено»; при следующем релизе он станет его описанием.
Changes not yet released collect under "Unreleased"; at the next release it becomes its notes.

## Не выпущено / Unreleased — готовится 0.1.0-alpha

### Русский
- Первая версия аддона: Шаблон с жидкостями, Кодировщик шаблонов с жидкостями (рецепты машин Silicon Age, множитель до ×16, инструменты остаются в машине) и Улучшенный МЭ-интерфейс шаблонов (газы и жидкости в точном количестве из жидкостного хранилища Extra Cells, задание ждёт, пока жидкости не хватает).
- Брак в машинах больше не вешает задание AE2: если прогон вышел браком, интерфейс сам берёт из сети ингредиенты одного прогона (предметы и газы) и отправляет их снова. Пока их нет — в окне «Брак: жду ингредиенты на повтор». Нужна версия Silicon Age с счётчиком прогонов машины.
- Новый вид в стиле AE2: Улучшенный МЭ-интерфейс шаблонов — 36 слотов под шаблоны (пустые с бледным силуэтом), экран статуса встроен в панель, рядом шкала жидкости к отправке. Кодировщик — большое окно: слева список всех машин с поиском, в центре рецепты с поиском (по результату, ингредиентам и жидкостям), справа слоты, множитель, «Записать» и раскладка выбранного рецепта. Новая иконка Шаблона с жидкостями.
- МЭ-шлюз завода: ставится вплотную к химическому или улучшенному химическому заводу и к МЭ-сети. Каждое вещество завода видно в терминале как крафт «Капля: …» (1000 капель = 1 ведро), шаблоны не нужны; заказанный газ приходит в жидкостное хранилище. В окне — сколько вёдер каждого вещества держать в сети (запас), подвоз сырья и воды из сети, режим «Только задания МЭ». Без сети завод работает как раньше. Нужна версия Silicon Age с поддержкой шлюза.
- Улучшенный МЭ-интерфейс сам следит за инструментом машины (алмазная проволока, фотошаблон…): износился — ставит новый из сети, в сети нет — заказывает автокрафт; когда инструмент почти износился, новый заказывается заранее. В окне видно, какого инструмента ждёт.
- Одинаковые машины с нескольких сторон интерфейса получают задания по очереди: первой — та, у которой меньше незаконченных прогонов; машина без инструмента — последней.
- Улучшенный МЭ-интерфейс сам забирает готовые предметы из машины в сеть, как шина импорта: только заказанное (что игрок сделал в машине сам, остаётся) и лом от брака, чтобы выходные слоты не забивались. Шина импорта больше не нужна; в окне — сколько забрано.
- Страница NEI «Шаблон с жидкостями»: как его сделать в кодировщике.

### English
- The addon's first version: the Fluid Pattern, the Fluid Pattern Encoder (Silicon Age machine recipes, a multiplier up to x16, tools stay in the machine) and the Improved ME Pattern Interface (gases and fluids in exact amounts from Extra Cells' fluid storage; a job waits while a fluid is short).
- A defect in a machine no longer hangs the AE2 job: when a run comes out as scrap, the interface takes one run's ingredients (items and gases) from the network and sends them again. While they are missing the screen says "Defect: waiting for ingredients to re-send". Needs a Silicon Age build with the machine's run counter.
- A new AE2-style look: the Improved ME Pattern Interface has 36 pattern slots (empty ones show a faint outline), the status screen set into the panel and a gauge of the fluid still to send. The Encoder is a large window: every machine in a list on the left with a search, its recipes in the middle with a search (by output, ingredients and fluids), the slots, multiplier, Encode and the picked recipe's layout on the right. A new Fluid Pattern icon.
- The ME Factory Gateway: placed against a Chemical or Improved Chemical Plant and the ME network. Each of the plant's substances shows in the terminal as a craftable "Drop: ..." (1000 drops = 1 bucket), no patterns needed; an ordered gas arrives in the fluid storage. Its screen sets how many buckets of each substance to keep in the network, feeds materials and water from the network and has an "ME jobs only" mode. Without a network the plant works as before. Needs a Silicon Age build that supports the gateway.
- The Improved ME Pattern Interface looks after the machine's tool (diamond wire, photomask...): worn out - a new one from the network, none there - autocrafting is asked; a nearly worn tool gets the next one crafted ahead. The screen shows the tool it waits for.
- Identical machines on several sides of the interface take jobs in turn: the one with the fewest unfinished runs first, a machine with no tool last.
- The Improved ME Pattern Interface takes the products out of the machine into the network itself, like an import bus: only what was ordered (what a player made in the machine stays) and the scrap of defects, so the output slots never jam. No import bus needed; the screen shows how much was taken.
- An NEI page for the Fluid Pattern: how it is made in the encoder.

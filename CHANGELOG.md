# Changelog / Журнал изменений — Silicon Age: AE2 + EC2 Compatibility

Изменения, которые ещё не вышли в релизе, копятся в разделе «Не выпущено»; при следующем релизе он станет его описанием.
Changes not yet released collect under "Unreleased"; at the next release it becomes its notes.

## Не выпущено / Unreleased

—

## 0.1.50-beta — 2026-12-15

### Русский
- **Первый публичный бета пре-релиз (`0.1.50-beta`).**
- **32-канальный Улучшенный МЭ-умный кабель (0.1.22, 0.1.25–0.1.26, 0.1.49–0.1.50):** работа в общих кондуит-бандлах Silicon Age, прямое автоподключение и бесшовная отрисовка стыков к шинам и терминалам AE2/EC2; исправлен `StackOverflowError` при загрузке чанков со смежными кабелями; сохранение прав при `ME Security Terminal`.
- **Улучшенный МЭ-интерфейс шаблонов и Кодировщик (0.1.21, 0.1.24, 0.1.26–0.1.27, 0.1.29, 0.1.35, 0.1.39, 0.1.46–0.1.47):** добавлен панельный вариант на кабель и обновлённые текстуры; поддержка плавилен, сторонних машин (вкл. AE2/AE2 Stuff), чисто жидкостных шаблонов, переключения OreDictionary в кодировщике и автокрафта Компрессора материи с автоматическим переключением режима (жидкость / капсулы); защита форм/инструментов от саморекурсии, игнор выключенных машин, автоперерегистрация шаблонов в `CraftingGrid` после рестарта мира.
- **МЭ-шлюз и МЭ-мультиконтроллер (0.1.30–0.1.34, 0.1.36–0.1.37, 0.1.40–0.1.43, 0.1.46, 0.1.48):** поддержка Наземного и Космического моста; дроблёные и очищенные руды в фильтре руд; EUV-маска, подвоз готовых кристаллов (Die) и выгрузка микросхем/лома для заводов электроники; экспорт твёрдых побочек из химзаводов; универсальный переключатель автокрафта сырья/жидкостей/инструментов и эквиваленты OreDictionary; режим распределения «Равномерно / По очереди»; единицы mB/вёдра; защита от дублирования заказов в CPU AE2 (`CraftCheckSA`), автоотмена осиротевших заказов и кнопка отмены в мультиконтроллере; исправлена отвязка и повторная привязка после снятия шлюза.
- **Новые терминалы, ячейки и инструменты:** панельный **МЭ-жидкостный терминал** с автокрафтом и инспектором (`0.1.15–0.1.18`), **МЭ-терминал интерфейсов** с отображением обычных AE2-интерфейсов (`0.1.23`, `0.1.26`), **МЭ-утилизатор жидкостей** до `200 B/s` (`0.1.19–0.1.20`, `0.1.41`), **МЭ-жидкостные ячейки** `256K / 1M / 4M / 16M` и `MONO 16K / 1M` (`0.1.38`, обновлённый крафт `16M` в `0.1.45`), **МЭ-квантовый мультитул** с зарядкой от брони/ранца IC2 (`0.1.28`, `0.1.44`).
- **Extra Cells 2 (0.1.14):** исправлен учёт при заполнении и опустошении баков Silicon Age через жидкостную шину хранения EC2.

### English
- **First public beta pre-release (`0.1.50-beta`).**
- **32-Channel Improved ME Smart Cable (0.1.22, 0.1.25–0.1.26, 0.1.49–0.1.50):** shared Silicon Age conduit bundles, direct auto-connection and seamless connector rendering to bare AE2/EC2 buses & terminals; fixed `StackOverflowError` on chunk reload with adjacent cables; preserved `ME Security Terminal` permissions.
- **Improved ME Pattern Interface & Encoder (0.1.21, 0.1.24, 0.1.26–0.1.27, 0.1.29, 0.1.35, 0.1.39, 0.1.46–0.1.47):** cable-mounted flat panel variant and refreshed textures; smelter support, custom foreign-machine mode (incl. AE2 / AE2 Stuff), fluid-only patterns, OreDict input variant switcher with NBT memory, Matter Compressor autocrafting with automatic liquid/capsule mode switching; tool/mold recursion guards, disabled-machine skipping, automatic `CraftingGrid` pattern re-registration on world reload.
- **ME Factory Gateway & ME Multicontroller (0.1.30–0.1.34, 0.1.36–0.1.37, 0.1.40–0.1.43, 0.1.46, 0.1.48):** Ground & Space Bridge support; crushed & purified ores in ore filter; EUV mask, ready Die feeding and chip/scrap export for electronics plants; solid by-product export from chemical plants; universal raw/fluid/tool autocraft toggle and OreDict equivalents; Even / Sequential scheduling; mB / Buckets toggle; duplicate AE2 CPU order fix (`CraftCheckSA`), orphaned-order auto-cancel and manual cancel button; fixed detaching and re-binding after breaking a linked gateway.
- **New Terminals, Cells & Tools:** cable-mounted **ME Fluid Terminal** with autocrafting & inspector (`0.1.15–0.1.18`), **ME Improved Interface Terminal** showing vanilla AE2 interfaces too (`0.1.23`, `0.1.26`), **ME Disposal Tank** up to `200 B/s` (`0.1.19–0.1.20`, `0.1.41`), **ME Fluid Storage Cells** `256K / 1M / 4M / 16M` & `MONO 16K / 1M` (`0.1.38`, updated `16M` recipe in `0.1.45`), **ME Quantum Multitool** with IC2 armor/pack charging (`0.1.28`, `0.1.44`).
- **Extra Cells 2 (0.1.14):** fixed fluid accounting when filling/draining Silicon Age tanks via EC2 fluid storage buses.

## 0.1.13

- Привязанный химический шлюз пополняет «Держать» из баков завода. При включённых «Побочных» он также выгружает излишки в жидкостное хранилище МЭ, сохраняя внутренний резерв.

## 0.1.12

- МЭ-мультиконтроллер: Ctrl + Shift меняет запас на 1 000. Обе кнопки показывают шаг при удержании клавиш.

## 0.1.11

- Полноэкранное меню МЭ-мультиконтроллера группирует заказы и привязанные заводы по типу. Во вкладке «Заводы» видны иконки контроллеров, координаты шлюзов, связь и состояние каждой линии. Нажмите название выбранного завода, введите имя и нажмите Enter.
- The full-screen multicontroller groups orders and factories by type. Select a factory to inspect its connection and production lines. Click its name and press Enter to rename it.

## 0.1.10

- Привязанный шлюз переносит готовые слитки с выхода завода в МЭ до расчёта запаса «Держать». При заполнении сети остаток остаётся на заводе.
- Linked ore plants export finished ingots before the controller schedules stock replenishment. Ingots that storage cannot accept remain in the output.

## 0.1.9

- Один МЭ-мультиконтроллер обслуживает улучшенные химические заводы и оба завода электроники. Для этих заводов требуется ядро с поддержкой учёта партий химии и электроники.
- В поле «Держать» можно задать до 100 000 предметов или вёдер на продукт. Кнопки «+» и «−» меняют запас на 1, с Shift на 10, с Ctrl на 100.
- The same controller supports advanced chemical plants and both electronics plants with the updated core. Stock targets range from 0 to 100,000 items or buckets per product. Shift changes the target by 10 and Ctrl by 100.

## 0.1.8

- МЭ-мультиконтроллер распределяет партии между улучшенными заводами. Карта памяти связывает шлюзы в одной сети. Для учёта партий требуется обновлённое ядро.
- The factory multicontroller shares orders between linked advanced ore plants and reconciles their production receipts after reconnecting.

## 0.1.7-alpha

- Шлюз показывает причину ожидания металлических линий. Рецепты линий без нужных машин автоматически скрываются в МЭ и возвращаются после установки оборудования.
- Metal lines report missing equipment and supplies. ME crafting options follow equipment changes and keep stock targets intact.

## 0.1.6-alpha — 2026-12-10

- В МЭ-шлюзе улучшенного завода откройте «Список руд», затем «Добавить руду». Можно выбрать до 27 руд для подвоза, найти их по названию или моду и удалить крестиком. Изменения видны сразу и сохраняются в мире.
- The improved plant gateway now has a searchable ore list. Choose up to 27 ores for delivery. Changes appear immediately and persist with the gateway.

## 0.1.5-alpha — 2026-12-10

- В МЭ-шлюзе улучшенного завода кнопка справа в заголовке переключает рудную линию. Работает на ядре 0.2.7.1n, в том числе без канала МЭ.
- The improved plant gateway now has an ore line switch in its title bar. It works on core 0.2.7.1n, including when the ME network is offline.

## 0.1.4-alpha — 2026-12-10

- Окно шлюза завода переработки: рядом с каждой рудой серым показан мод (несколько модов добавляют, например, медную руду), поиск ищет и по моду. Выпадающий список шире, в нём до 256 руд. Подсказки без кавычек-ёлочек, которых нет в шрифте сборки.
- Ore plant gateway window: each ore shows its mod in grey (several mods add copper ore, for example); the search also matches the mod. The drop-down is wider and lists up to 256 ores. Texts no longer use guillemets missing from the pack's font.

## 0.1.3-alpha — 2026-12-10

- Исправлено наложение инвентаря игрока на таблицы МЭ-шлюза. У обычного завода переработки теперь 27 ячеек фильтра руд.
- Fixed the player inventory drawing over gateway tables. The ordinary ore plant now has 27 ore filter slots.
- МЭ-шлюз обычного завода переработки: в окне больше нет инвентаря игрока. Руды выбираются кнопкой «Добавить руду» из выпадающего списка с поиском. В списке только руды, которые завод может переработать сейчас. Выбранные руды показаны строками, убрать — крестиком или ПКМ. Руда, которую завод сейчас не берёт, помечена «не берёт».
- The ordinary ore plant's ME gateway: no player inventory in the window. Ores are picked with «Add an ore» from a drop-down list with a search, listing only the ores the plant can process now. The chosen ores are shown as rows, removed with the cross or a right-click. An ore the plant doesn't take now is marked «not taken».

## 0.1.1-alpha — 2026-12-10

### Русский
- МЭ-шлюз поддерживает все заводы. У обычного завода переработки есть список образцов для подвоза руд и выгрузка готового в МЭ. Улучшенный завод переработки и оба завода электроники принимают заказы и держат запас фиксированных изделий в штуках.
- МЭ-шлюз завода: кнопка «Сырьё: пыль / руда / выкл» — что подвозить первым (пыль или дроблёную руду); если выбранного нет в сети, подвозится другое. Кнопка «Побочные» — всё, что копится на заводе по выключенным линиям (например, кислород при заказе аргона), уходит в жидкостное хранилище МЭ. Длинные подсказки блоков, шаблонов и капель переносятся на строки и не выходят за экран.
- Первая версия аддона: Шаблон с жидкостями, Кодировщик шаблонов с жидкостями (рецепты машин Silicon Age, множитель до ×16, инструменты остаются в машине) и Улучшенный МЭ-интерфейс шаблонов (газы и жидкости в точном количестве из жидкостного хранилища Extra Cells, задание ждёт, пока жидкости не хватает).
- Брак в машинах больше не вешает задание AE2: если прогон вышел браком, интерфейс сам берёт из сети ингредиенты одного прогона (предметы и газы) и отправляет их снова. Пока их нет — в окне «Брак: жду ингредиенты на повтор». Нужна версия Silicon Age с счётчиком прогонов машины.
- Новый вид в стиле AE2: Улучшенный МЭ-интерфейс шаблонов — 36 слотов под шаблоны (пустые с бледным силуэтом), экран статуса встроен в панель, рядом шкала жидкости к отправке. Кодировщик — большое окно: слева список всех машин с поиском, в центре рецепты с поиском (по результату, ингредиентам и жидкостям), справа слоты, множитель, «Записать» и раскладка выбранного рецепта. Новая иконка Шаблона с жидкостями.
- МЭ-шлюз завода: ставится вплотную к химическому или улучшенному химическому заводу и к МЭ-сети. Каждое вещество завода видно в терминале как крафт «Капля: …» (1000 капель = 1 ведро), шаблоны не нужны; заказанный газ приходит в жидкостное хранилище. В окне — сколько вёдер каждого вещества держать в сети (запас), подвоз сырья и воды из сети, режим «Только задания МЭ». Без сети завод работает как раньше. Нужна версия Silicon Age с поддержкой шлюза.
- Улучшенный МЭ-интерфейс сам следит за инструментом машины (алмазная проволока, фотошаблон…): износился — ставит новый из сети, в сети нет — заказывает автокрафт; когда инструмент почти износился, новый заказывается заранее. В окне видно, какого инструмента ждёт.
- Одинаковые машины с нескольких сторон интерфейса получают задания по очереди: первой — та, у которой меньше незаконченных прогонов; машина без инструмента — последней.
- Улучшенный МЭ-интерфейс сам забирает готовые предметы из машины в сеть, как шина импорта: только заказанное (что игрок сделал в машине сам, остаётся) и лом от брака, чтобы выходные слоты не забивались. Жидкости рецепта он сливает из выходных баков машины в жидкостное хранилище. Кнопка «Поб.» в окне — забирать и побочные продукты (всё из выходных слотов и баков машин, куда шли задания). Шина импорта больше не нужна; в окне — сколько забрано (шт. и mB).
- Страница NEI «Шаблон с жидкостями»: как его сделать в кодировщике.

### English
- The ME Factory Gateway supports all plants. The ordinary ore plant uses ore samples to select deliveries and exports its outputs to ME. The improved ore plant and both electronics plants expose their fixed products as item orders and stock targets.
- ME Factory Gateway: a «Feed: dust / ore / off» button - which goes first, the dust or the crushed ore; when the network has none of it, the other. A «By-products» button - whatever piles up in the plant for the lines that are off (say, oxygen while argon is ordered) goes into the ME fluid storage. Long tooltips of the blocks, patterns and drops are wrapped and stay on the screen.
- The addon's first version: the Fluid Pattern, the Fluid Pattern Encoder (Silicon Age machine recipes, a multiplier up to x16, tools stay in the machine) and the Improved ME Pattern Interface (gases and fluids in exact amounts from Extra Cells' fluid storage; a job waits while a fluid is short).
- A defect in a machine no longer hangs the AE2 job: when a run comes out as scrap, the interface takes one run's ingredients (items and gases) from the network and sends them again. While they are missing the screen says "Defect: waiting for ingredients to re-send". Needs a Silicon Age build with the machine's run counter.
- A new AE2-style look: the Improved ME Pattern Interface has 36 pattern slots (empty ones show a faint outline), the status screen set into the panel and a gauge of the fluid still to send. The Encoder is a large window: every machine in a list on the left with a search, its recipes in the middle with a search (by output, ingredients and fluids), the slots, multiplier, Encode and the picked recipe's layout on the right. A new Fluid Pattern icon.
- The ME Factory Gateway: placed against a Chemical or Improved Chemical Plant and the ME network. Each of the plant's substances shows in the terminal as a craftable "Drop: ..." (1000 drops = 1 bucket), no patterns needed; an ordered gas arrives in the fluid storage. Its screen sets how many buckets of each substance to keep in the network, feeds materials and water from the network and has an "ME jobs only" mode. Without a network the plant works as before. Needs a Silicon Age build that supports the gateway.
- The Improved ME Pattern Interface looks after the machine's tool (diamond wire, photomask...): worn out - a new one from the network, none there - autocrafting is asked; a nearly worn tool gets the next one crafted ahead. The screen shows the tool it waits for.
- Identical machines on several sides of the interface take jobs in turn: the one with the fewest unfinished runs first, a machine with no tool last.
- The Improved ME Pattern Interface takes the products out of the machine into the network itself, like an import bus: only what was ordered (what a player made in the machine stays) and the scrap of defects, so the output slots never jam. It drains the recipe's fluids from the machine's output tanks into the fluid storage. The "By" button in the screen takes by-products too (everything in the output slots and tanks of the machines it sent jobs to). No import bus needed; the screen shows how much was taken (items and mB).
- An NEI page for the Fluid Pattern: how it is made in the encoder.

# Java Core и ООП: вопросы со скрининга

![Java на примерах «Полки». От объектов в памяти до одновременной работы потоков.](../illustrations/java-core/cover.svg)

> **Как пользоваться:** семь частей — по одной на каждый день курса, по 30–40 минут. Сначала ответь на вопрос **вслух**, своими словами, потом открой ответ и сверься. Не зубри формулировки: на собеседовании ценится понимание и пример, а не определение из учебника.
>
> Где можно, ответы привязаны к коду «Полки». Используй эти примеры: они показывают, что ты применяла знания на практике.

## Часть 1. ООП (день 1)

![Интерфейс Clock — контракт → Реализация — системные или фиксированные часы → LoanService — принимает зависимость.](../illustrations/java-core/chast-1-oop-den-1.svg)

<details><summary>1. Какие четыре принципа ООП ты знаешь?</summary>

![Абстракция — выделить контракт. Инкапсуляция — скрыть детали. Наследование — расширить тип. Полиморфизм — выбрать реализацию.](../illustrations/java-core/otvet-1-kakie-chetyre-printsipa-oop-ty-znaesh.svg)

**Инкапсуляция, наследование, полиморфизм, абстракция.**

- **Инкапсуляция** — объект сам отвечает за своё состояние: поля скрыты (`private`), менять их можно только через методы, которые соблюдают правила. В «Полке» у сущности `Loan` нет сеттеров: закрыть выдачу можно только методом `markReturned(now)`, поэтому выдача не окажется в бессмысленном состоянии.
- **Наследование** — класс получает поля и методы родителя и может их расширять. Наши исключения `NotFoundException` и `BusinessRuleException` наследуются от `RuntimeException`; `ApiErrorHandler` наследуется от `ResponseEntityExceptionHandler` и получает готовую обработку стандартных ошибок.
- **Полиморфизм** — один интерфейс, разные реализации: код работает с типом-интерфейсом, а поведение зависит от реального объекта. Spring Security работает с интерфейсом `UserDetails`, а реальный объект — наш `CurrentUser`.
- **Абстракция** — выделяем главное и скрываем детали. Репозиторий `LoanRepository` — абстракция над базой: сервис вызывает `countByUserIdAndReturnedAtIsNull`, не зная, какой SQL выполнится.
</details>

<details><summary>2. Чем класс отличается от объекта?</summary>

![Класс Book — описывает поля → new Book — создаёт экземпляр → Объект — хранит свои значения.](../illustrations/java-core/otvet-2-chem-klass-otlichaetsya-ot-ob-ekta.svg)

Класс — описание (шаблон): какие поля и методы будут у объектов. Объект — конкретный экземпляр класса в памяти со своими значениями полей. `Book` — класс; «Чистый код, 2 экземпляра» — объект.
</details>

<details><summary>3. Чем интерфейс отличается от абстрактного класса?</summary>

![Интерфейс — описывает возможности. Абстрактный класс — общие поля и поведение.](../illustrations/java-core/otvet-3-chem-interfeys-otlichaetsya-ot-abstraktnogo-klassa.svg)

- **Интерфейс** описывает, **что** умеет объект (контракт). Класс может реализовать **много** интерфейсов. Полей-состояния нет (только константы); с Java 8 можно писать методы по умолчанию (`default`) и статические методы.
- **Абстрактный класс** — «недоделанный» класс: может хранить состояние (поля), иметь конструктор, готовые и абстрактные методы. Наследоваться можно только от **одного** класса.

Когда что: интерфейс — чтобы задать контракт для разных, не связанных между собой классов (`UserDetails`, `CommandLineRunner`). Абстрактный класс — чтобы у родственных классов было общее состояние и общий код.
</details>

<details><summary>4. Чем перегрузка отличается от переопределения?</summary>

![Перегрузка — выбор сигнатуры компилятором. Переопределение — выбор реализации во время вызова.](../illustrations/java-core/otvet-4-chem-peregruzka-otlichaetsya-ot-pereopredeleniya.svg)

- **Перегрузка** (overloading) — в одном классе несколько методов с **одним именем и разными параметрами**. Какой вызвать, решает компилятор. Пример: `PageRequest.of(page, size)` и `PageRequest.of(page, size, sort)`.
- **Переопределение** (overriding) — наследник заменяет реализацию метода родителя **с той же сигнатурой**. Какой метод вызвать, решается во время выполнения по реальному типу объекта. Пример: `CurrentUser` переопределяет `getUsername()` из `UserDetails`; `ApiErrorHandler` переопределяет `handleMethodArgumentNotValid`. Аннотация `@Override` просит компилятор проверить, что метод действительно переопределяет родительский.
</details>

<details><summary>5. Что лучше — наследование или композиция?</summary>

![Наследование — является разновидностью. Композиция — содержит зависимость.](../illustrations/java-core/otvet-5-chto-luchshe-nasledovanie-ili-kompozitsiya.svg)

Обычно **композиция** («имеет», has-a): класс содержит другие объекты и делегирует им работу. `LoanService` не наследуется от репозиториев, а **содержит** их в полях и вызывает. Так классы слабее связаны и их легче менять и тестировать.

Наследование («является», is-a) уместно, когда наследник действительно является разновидностью родителя и соблюдает его поведение. Злоупотребление наследованием даёт хрупкие иерархии: изменение родителя ломает наследников.
</details>

<details><summary>6. Что такое SOLID?</summary>

![Инверсия зависимостей — пример принципа D → LoanService — зависит от Clock → Тест — передаёт Clock.fixed.](../illustrations/java-core/otvet-6-chto-takoe-solid.svg)

Пять принципов проектирования классов:

- **S** — Single Responsibility (единственная ответственность): у класса одна причина меняться. Контроллер отвечает за HTTP, сервис — за правила, репозиторий — за базу.
- **O** — Open/Closed (открыт для расширения, закрыт для изменения): новое поведение добавляем новыми классами, а не правкой старых. Новое исключение — новый метод `@ExceptionHandler`, существующие не трогаем.
- **L** — Liskov Substitution (подстановка Лисков): наследника можно подставить вместо родителя, и ничего не сломается. `CurrentUser` можно использовать везде, где ждут `UserDetails`.
- **I** — Interface Segregation (разделение интерфейсов): лучше несколько маленьких интерфейсов, чем один огромный. Клиент не должен зависеть от методов, которые ему не нужны.
- **D** — Dependency Inversion (инверсия зависимостей): зависеть от абстракций, а не от конкретных классов. Сервисы получают репозитории-интерфейсы через конструктор, а реализацию подставляет Spring.
</details>

<details><summary>7. Что такое модификаторы доступа?</summary>

![private — внутри класса. package-private — внутри пакета. public — доступ извне.](../illustrations/java-core/otvet-7-chto-takoe-modifikatory-dostupa.svg)

- `private` — только внутри класса;
- без модификатора (package-private) — внутри пакета;
- `protected` — внутри пакета и в наследниках;
- `public` — везде.

В «Полке» пустой конструктор сущностей `protected`: Hibernate может его вызвать, а в обычном коде им не пользуются.
</details>

<details><summary>8. Что такое static?</summary>

![Поле объекта — значение у экземпляра. static — член принадлежит классу.](../illustrations/java-core/otvet-8-chto-takoe-static.svg)

Член класса, а не объекта: `static`-поле одно на весь класс, `static`-метод вызывается без объекта (`LoggerFactory.getLogger(...)`). Из `static`-метода нельзя обратиться к полям объекта — объекта нет. Пример: `private static final Logger log` — один логгер на класс, а не на каждый объект.
</details>

<details><summary>9. Что значит final для переменной, метода и класса?</summary>

![Переменная — без переприсваивания. Метод — без переопределения. Класс — без наследования.](../illustrations/java-core/otvet-9-chto-znachit-final-dlya-peremennoy-metoda-i-klassa.svg)

- **Переменная** — присвоить значение можно один раз. Поля с зависимостями в «Полке» `final`: их задают в конструкторе, и больше они не меняются.
- **Метод** — нельзя переопределить в наследнике.
- **Класс** — нельзя наследоваться (например, `String`). Поэтому сущности JPA не делают `final`: Hibernate создаёт их наследников-прокси.

Важно: `final`-ссылка на объект не делает сам объект неизменяемым — нельзя только перенаправить ссылку.
</details>

## Часть 2. Object, String, типы (день 2)

![Две ссылки — на разные строки. == — сравнивает ссылки. equals — сравнивает текст.](../illustrations/java-core/chast-2-object-string-tipy-den-2.svg)

<details><summary>1. Чем == отличается от equals?</summary>

![Две ссылки — на разные строки. == — сравнивает ссылки. equals — сравнивает текст.](../illustrations/java-core/chast-2-object-string-tipy-den-2.svg)

`==` для объектов сравнивает **ссылки**: это один и тот же объект в памяти или нет. `equals` сравнивает **содержимое** — как его определил класс. Для примитивов `==` сравнивает значения.

```java
String a = new String("книга");
String b = new String("книга");
System.out.println(a == b);       // false — два разных объекта
System.out.println(a.equals(b));  // true — одинаковое содержимое
```
</details>

<details><summary>2. Что такое контракт equals и hashCode?</summary>

![equals вернул true — объекты равны → hashCode — обязан совпасть.](../illustrations/java-core/otvet-2-chto-takoe-kontrakt-equals-i-hashcode.svg)

Если `a.equals(b)`, то обязательно `a.hashCode() == b.hashCode()`. Обратное не обязательно: одинаковый хэш бывает у разных объектов (коллизия). Кроме того, `equals` должен быть рефлексивным, симметричным, транзитивным и не падать на `null`.

Почему важно: `HashMap` и `HashSet` сначала ищут по `hashCode`, потом сверяют через `equals`. Переопределила `equals` без `hashCode` — два «равных» объекта окажутся в разных корзинах, и `set.contains(...)` их не найдёт. Поэтому переопределяют всегда **оба** метода. У `record` они генерируются автоматически по всем полям.
</details>

<details><summary>3. Как правильно делать equals и hashCode для сущностей JPA?</summary>

![До сохранения — id ещё отсутствует → После сохранения — id назначен → HashSet — ключу нужен стабильный хэш.](../illustrations/java-core/otvet-3-kak-pravil-no-delat-equals-i-hashcode-dlya-sushchnostey-jpa.svg)

Сложный вопрос, на уровне стажёра достаточно понимать проблему. У новой сущности `id == null`, после сохранения он появляется. Если `hashCode` зависит от `id`, объект, положенный в `HashSet` до сохранения, «потеряется» в нём после сохранения. Частое решение: сравнивать по `id` в `equals`, а `hashCode` возвращать константу для класса (`getClass().hashCode()`), либо использовать естественный ключ (например, email). В «Полке» мы `equals`/`hashCode` в сущностях не переопределяем и не кладём сущности в `Set`, поэтому проблема не возникает.
</details>

<details><summary>4. Почему String неизменяемый (immutable)?</summary>

![Исходная строка — «код» → toUpperCase() — возвращает другую строку → Результат — «КОД».](../illustrations/java-core/otvet-4-pochemu-string-neizmenyaemyy-immutable.svg)

Любая «модификация» строки создаёт новую строку, старая не меняется. Зачем так сделано:

- **пул строк**: одинаковые литералы хранятся в одном экземпляре, и это безопасно, только если их нельзя изменить;
- **безопасность**: строку с паролем или адресом нельзя подменить после проверки;
- **кэширование хэша** и безопасное использование как ключа в `HashMap`;
- **потокобезопасность** без синхронизации.
</details>

<details><summary>5. Что такое пул строк (String pool)?</summary>

![Литерал «Полка» — в первом классе. Тот же литерал — во втором классе. Пул строк — общий объект String.](../illustrations/java-core/otvet-5-chto-takoe-pul-strok-string-pool.svg)

Область памяти, где хранятся строковые литералы. `String a = "книга"; String b = "книга";` — обе переменные указывают на **один** объект из пула, поэтому `a == b` даст `true`. `new String("книга")` всегда создаёт новый объект вне пула. Отсюда правило: строки всегда сравнивай через `equals`.
</details>

<details><summary>6. Зачем StringBuilder?</summary>

![StringBuilder — изменяемый буфер → append — дописать фрагменты → toString — получить итоговую строку.](../illustrations/java-core/otvet-6-zachem-stringbuilder.svg)

Раз `String` неизменяемый, склейка в цикле (`s += x`) каждый раз создаёт новую строку — это медленно и расходует память. `StringBuilder` — изменяемый буфер: `append` дописывает в него без создания новых объектов, в конце вызывается `toString()`. `StringBuffer` — то же самое, но потокобезопасный и поэтому медленнее.
</details>

<details><summary>7. Чем примитивы отличаются от классов-обёрток?</summary>

![int — числовое значение. Integer — ссылка на объект, возможен null.](../illustrations/java-core/otvet-7-chem-primitivy-otlichayutsya-ot-klassov-obertok.svg)

Примитивы (`int`, `long`, `boolean`…) хранят значение, не могут быть `null`, быстрые. Обёртки (`Integer`, `Long`, `Boolean`…) — объекты: могут быть `null`, нужны в коллекциях и дженериках. В «Полке» `Integer publishedYear` — обёртка, потому что год в базе может быть NULL, а `int totalCopies` — примитив, потому что число экземпляров есть всегда.

**Автоупаковка** (autoboxing) — Java сама превращает `int` в `Integer` и обратно. Ловушка: распаковка `null` в примитив даёт `NullPointerException`.
</details>

<details><summary>8. Почему `Integer a = 127, b = 127; a == b` — true, а для 128 — false?</summary>

![127 — обязательный кэш Integer. 128 — совпадение ссылок не гарантировано. equals — проверяет значение.](../illustrations/java-core/otvet-8-pochemu-integer-a-127-b-127-a-b-true-a-dlya-128-false.svg)

`Integer` кэширует объекты для значений от −128 до 127: при автоупаковке берётся готовый объект из кэша, поэтому ссылки совпадают. 128 в кэш не входит — создаются два разных объекта, и `==` сравнивает ссылки. Вывод: обёртки сравнивай через `equals`.
</details>

<details><summary>9. Какие методы есть у класса Object?</summary>

![equals — сравнение объектов. hashCode — хэш для коллекций. toString — текстовое представление.](../illustrations/java-core/otvet-9-kakie-metody-est-u-klassa-object.svg)

`equals`, `hashCode`, `toString`, `getClass`, `clone`, `finalize` (устарел), а также `wait`, `notify`, `notifyAll` для многопоточности. Все классы Java наследуются от `Object`.
</details>

## Часть 3. Коллекции (день 3)

![List — порядок и повторы. Set — уникальные элементы. Map — значения по ключу.](../illustrations/java-core/chast-3-kollektsii-den-3.svg)

<details><summary>1. Какие основные интерфейсы коллекций ты знаешь?</summary>

![List — порядок и повторы. Set — уникальные элементы. Map — значения по ключу.](../illustrations/java-core/chast-3-kollektsii-den-3.svg)

- `List` — упорядоченный список с индексами, допускает дубликаты (`ArrayList`, `LinkedList`).
- `Set` — множество без дубликатов (`HashSet`, `LinkedHashSet`, `TreeSet`).
- `Queue` / `Deque` — очередь и двусторонняя очередь (`ArrayDeque`, `LinkedList`, `PriorityQueue`).
- `Map` — пары «ключ → значение», ключи уникальны (`HashMap`, `LinkedHashMap`, `TreeMap`). `Map` не наследуется от `Collection`.
</details>

<details><summary>2. Чем ArrayList отличается от LinkedList?</summary>

![ArrayList — индекс в массиве. LinkedList — цепочка связанных узлов.](../illustrations/java-core/otvet-2-chem-arraylist-otlichaetsya-ot-linkedlist.svg)

- **`ArrayList`** — внутри массив. Доступ по индексу мгновенный — O(1). Вставка и удаление в середине — O(n): нужно сдвинуть элементы. Когда массив заполнен, создаётся новый, в полтора раза больше, и элементы копируются.
- **`LinkedList`** — двусвязный список узлов. Вставка и удаление по уже найденной позиции — O(1), но доступ по индексу — O(n): нужно пройти узлы.

На практике почти всегда используют `ArrayList`: он быстрее из-за того, как процессор работает с памятью, и расходует меньше памяти.
</details>

<details><summary>3. Как устроен HashMap?</summary>

![Ключ — вычислить hashCode → Корзина — ограничить область поиска → equals — найти нужную запись.](../illustrations/java-core/otvet-3-kak-ustroen-hashmap.svg)

Внутри — массив «корзин» (buckets). Чтобы положить пару:

1. Вычисляется `hashCode()` ключа, по нему — номер корзины.
2. Если в корзине пусто — пара кладётся туда.
3. Если там уже есть элементы (**коллизия**), ключи сравниваются через `equals`: такой же ключ — значение заменяется, иначе пара добавляется в корзину. Внутри корзины элементы хранятся списком, а если их стало больше 8 — сбалансированным деревом (с Java 8).
4. Когда элементов становится больше 75% от числа корзин (**load factor** 0.75), массив увеличивается вдвое, и все элементы перераспределяются.

В среднем `get` и `put` работают за O(1). Отсюда важность правильных `hashCode` и `equals` у ключей. Порядок элементов в `HashMap` не гарантирован.
</details>

<details><summary>4. Как устроен HashSet?</summary>

![Элемент — служит ключом → HashMap — хранит уникальные ключи → Set — дубликат не добавится.](../illustrations/java-core/otvet-4-kak-ustroen-hashset.svg)

Внутри — `HashMap`: элементы множества хранятся как ключи, а значение — одна общая заглушка. Поэтому правила те же: уникальность определяется через `hashCode` + `equals`.
</details>

<details><summary>5. Чем HashMap отличается от LinkedHashMap и TreeMap?</summary>

![HashMap — порядок не задан. LinkedHashMap — предсказуемый порядок обхода. TreeMap — порядок по ключу.](../illustrations/java-core/otvet-5-chem-hashmap-otlichaetsya-ot-linkedhashmap-i-treemap.svg)

- `HashMap` — порядок не гарантирован, O(1).
- `LinkedHashMap` — помнит порядок добавления.
- `TreeMap` — ключи отсортированы (красно-чёрное дерево), операции — O(log n). Ключи должны быть сравнимыми (`Comparable`) или нужен `Comparator`.
</details>

<details><summary>6. Чем Comparable отличается от Comparator?</summary>

![Comparable — естественный порядок типа. Comparator — отдельное правило сравнения.](../illustrations/java-core/otvet-6-chem-comparable-otlichaetsya-ot-comparator.svg)

`Comparable` — «естественный» порядок, который класс задаёт сам, реализуя `compareTo` (у `String` — по алфавиту). `Comparator` — внешнее правило сравнения, которое можно передать отдельно: `books.sort(Comparator.comparing(Book::getTitle))`. Одних и тех же объектов может быть много компараторов.
</details>

<details><summary>7. Что такое ConcurrentModificationException?</summary>

![Итератор — начал обход → Внешнее изменение — структура коллекции изменилась → Следующий шаг — возможна ошибка обхода.](../illustrations/java-core/otvet-7-chto-takoe-concurrentmodificationexception.svg)

Исключение, если изменить коллекцию (добавить или удалить элемент) во время её обхода циклом for-each — итератор замечает, что коллекция изменилась. Решения: удалять через `iterator.remove()`, использовать `removeIf(...)` или собрать новую коллекцию через Stream API.
</details>

<details><summary>8. Что вернёт List.of(...) и чем он отличается от new ArrayList<>()?</summary>

![List.of — неизменяемый список. new ArrayList — изменяемый список.](../illustrations/java-core/otvet-8-chto-vernet-list-of-i-chem-on-otlichaetsya-ot-new-arraylist.svg)

`List.of(...)` — **неизменяемый** список: `add` или `remove` бросят `UnsupportedOperationException`, `null` внутри не допускается. `new ArrayList<>()` — обычный изменяемый. В «Полке» `CurrentUser.getAuthorities()` возвращает `List.of(...)` — список прав не должен меняться снаружи. `stream().toList()` тоже возвращает неизменяемый список.
</details>

## Часть 4. Исключения, дженерики (день 4)

![List<Book> — проверка типов при компиляции. Исключение — путь обработки ошибки при выполнении.](../illustrations/java-core/chast-4-isklyucheniya-dzheneriki-den-4.svg)

<details><summary>1. Как устроена иерархия исключений?</summary>

![Throwable — базовый тип. Error — серьёзные сбои. Exception — исключения программы.](../illustrations/java-core/otvet-1-kak-ustroena-ierarkhiya-isklyucheniy.svg)

```
Throwable
├── Error            — серьёзные проблемы JVM (OutOfMemoryError, StackOverflowError), обычно не ловят
└── Exception
    ├── RuntimeException  — непроверяемые: NullPointerException, IllegalArgumentException, наши BusinessRuleException
    └── остальные         — проверяемые: IOException, SQLException
```
</details>

<details><summary>2. Чем checked отличается от unchecked?</summary>

![Checked — обработать или объявить. Unchecked — нет проверки компилятором.](../illustrations/java-core/otvet-2-chem-checked-otlichaetsya-ot-unchecked.svg)

**Checked** (проверяемые, наследники `Exception`, кроме `RuntimeException`) — компилятор заставляет их обработать (`try/catch`) или объявить в `throws`. Обычно это внешние проблемы, которые можно предусмотреть: файл не найден, сеть недоступна.

**Unchecked** (наследники `RuntimeException`) — обрабатывать не заставляют. Обычно это ошибки программы или нарушение правил.

В «Полке» свои исключения — unchecked: не нужно писать `throws` по всей цепочке вызовов, а `@Transactional` по умолчанию откатывает транзакцию только при unchecked-исключениях.
</details>

<details><summary>3. Что такое try-with-resources?</summary>

![Вход в try — открыть ресурс → Работа — использовать ресурс → Выход — автоматический close.](../illustrations/java-core/otvet-3-chto-takoe-try-with-resources.svg)

Конструкция `try (ресурс) { ... }`, которая сама закрывает ресурс в конце блока — даже если вылетело исключение. Ресурс должен реализовать `AutoCloseable`. Без неё закрывать приходилось вручную в `finally`, и легко было забыть. В «Полке» так закрываются `Connection`, `PreparedStatement` и `ResultSet` в `JdbcPlayground`.
</details>

<details><summary>4. Выполнится ли finally, если в try есть return?</summary>

![return в try — вычислить значение → finally — выполнить блок → Возврат — если finally завершился нормально.](../illustrations/java-core/otvet-4-vypolnitsya-li-finally-esli-v-try-est-return.svg)

Да: `finally` выполняется всегда, в том числе после `return` и после исключения. Не выполнится, только если JVM завершилась (`System.exit`) или процесс убили. Писать `return` внутри `finally` плохо: он «проглотит» исключение и перекроет результат.
</details>

<details><summary>5. Зачем создавать свои исключения?</summary>

![Нарушен лимит — причина в сервисе → BusinessRuleException — отдельный тип → Обработчик — возвращает 409.](../illustrations/java-core/otvet-5-zachem-sozdavat-svoi-isklyucheniya.svg)

Чтобы ошибка говорила на языке предметной области и её можно было обработать отдельно. В «Полке» `NotFoundException`, `BusinessRuleException` и `ForbiddenException` отражают смысл ошибки, а обработчик по типу превращает их в 404, 409 и 403. Сообщение исключения понятно человеку: «Все экземпляры «Чистый код» сейчас на руках».
</details>

<details><summary>6. Что такое дженерики и зачем они?</summary>

![List<Book> — задан тип → Компилятор — проверяет элементы → get — возвращает Book.](../illustrations/java-core/otvet-6-chto-takoe-dzheneriki-i-zachem-oni.svg)

Параметры типов: `List<Book>` вместо просто `List`. Компилятор проверяет, что в список кладут только книги, и не нужно приводить типы при чтении. Пример из «Полки»: `JpaRepository<Loan, Long>` — репозиторий для сущности `Loan` с ключом `Long`; `PageResponse<T>` — страница любых элементов.
</details>

<details><summary>7. Что такое стирание типов (type erasure)?</summary>

![List<Book> — параметр типа в исходнике → Компиляция — проверка и стирание → JVM — общий класс List.](../illustrations/java-core/otvet-7-chto-takoe-stiranie-tipov-type-erasure.svg)

Дженерики существуют только на этапе компиляции. В байт-коде `List<Book>` и `List<User>` — один и тот же `List`. Поэтому нельзя написать `new T()` или проверить `obj instanceof List<Book>`: во время выполнения параметр типа неизвестен.
</details>

<details><summary>8. Что значат `? extends` и `? super`?</summary>

![? extends Book — читать как Book |. super Book — можно добавлять Book.](../illustrations/java-core/otvet-8-chto-znachat-extends-i-super.svg)

Ограниченные подстановочные типы. `List<? extends Number>` — список чего-то, что является `Number` или его наследником: из него можно **читать** как `Number`, но нельзя добавлять. `List<? super Integer>` — список `Integer` или его предков: в него можно **добавлять** `Integer`. Правило PECS: Producer Extends, Consumer Super.
</details>

## Часть 5. Java 8 и новее (день 5)

![Поток книг — stream() → filter — оставить подходящие → map — получить названия.](../illustrations/java-core/chast-5-java-8-i-novee-den-5.svg)

<details><summary>1. Что такое лямбда-выражение и функциональный интерфейс?</summary>

![Один абстрактный метод — контракт интерфейса → Лямбда — задаёт поведение → Вызов — исполняется её тело.](../illustrations/java-core/otvet-1-chto-takoe-lyambda-vyrazhenie-i-funktsional-nyy-interfeys.svg)

Функциональный интерфейс — интерфейс с **одним** абстрактным методом (`Runnable`, `Comparator`, `Function`). Лямбда — короткая запись его реализации: `(a, b) -> a + b`. Пример из «Полки»: `orElseThrow(() -> new NotFoundException("Книга не найдена"))` — лямбда реализует `Supplier`.

Стандартные функциональные интерфейсы: `Function<T,R>` (превращает T в R), `Predicate<T>` (проверяет условие), `Supplier<T>` (поставляет значение), `Consumer<T>` (принимает значение и что-то делает).
</details>

<details><summary>2. Что такое ссылка на метод?</summary>

![Лямбда — book → book.getTitle(). Ссылка на метод — Book::getTitle.](../illustrations/java-core/otvet-2-chto-takoe-ssylka-na-metod.svg)

Ещё более короткая запись лямбды, которая просто вызывает существующий метод: `BookResponse::from` вместо `b -> BookResponse.from(b)`, `CurrentUser::new` вместо `u -> new CurrentUser(u)`. Оба примера — из «Полки».
</details>

<details><summary>3. Что такое Stream API?</summary>

![Поток книг — stream() → filter — оставить подходящие → map — получить названия.](../illustrations/java-core/chast-5-java-8-i-novee-den-5.svg)

Способ обработать коллекцию цепочкой операций: отфильтровать, преобразовать, собрать результат. Пример из `LoanApiController`:

```java
loanService.overdue().stream()      // поток выдач
        .map(this::toResponse)      // каждую превратить в DTO
        .toList();                  // собрать в список
```

Операции бывают **промежуточные** (`filter`, `map`, `sorted` — возвращают новый поток) и **терминальные** (`toList`, `collect`, `count`, `forEach` — запускают обработку и дают результат). Потоки **ленивые**: пока не вызвана терминальная операция, ничего не выполняется. Поток одноразовый: после терминальной операции его нельзя использовать снова.
</details>

<details><summary>4. Чем map отличается от flatMap?</summary>

![map — один результат на элемент. flatMap — объединяет вложенные потоки.](../illustrations/java-core/otvet-4-chem-map-otlichaetsya-ot-flatmap.svg)

`map` превращает каждый элемент в один новый элемент. `flatMap` превращает каждый элемент в поток и «склеивает» все потоки в один. Например, из списка читателей получить общий поток всех их выдач: `readers.stream().flatMap(r -> r.getLoans().stream())`.
</details>

<details><summary>5. Что такое Optional и как им правильно пользоваться?</summary>

![findById — книга может отсутствовать. Есть значение — применить map. Пусто — обработать отсутствие.](../illustrations/java-core/otvet-5-chto-takoe-optional-i-kak-im-pravil-no-pol-zovat-sya.svg)

Контейнер, в котором значение может быть, а может не быть. Он явно говорит «результата может не оказаться» вместо того, чтобы вернуть `null`. Репозиторий возвращает `Optional<User> findByEmail(...)`, и в «Полке» мы пишем `users.findById(id).orElseThrow(() -> new NotFoundException(...))`.

Правильно: `orElseThrow`, `orElse`, `map`, `ifPresent`. Неправильно: `optional.get()` без проверки (это тот же `NullPointerException`, только в профиль) и `Optional` в полях классов и параметрах методов.
</details>

<details><summary>6. Что такое record?</summary>

![Компоненты record — данные конструктора → Компилятор — добавляет методы → DTO — чтение через аксессоры.](../illustrations/java-core/otvet-6-chto-takoe-record.svg)

Короткая запись неизменяемого класса с данными (Java 16): `record BookResponse(Long id, String title, ...)`. Компилятор сам создаёт `private final` поля, конструктор, методы доступа (`title()`), `equals`, `hashCode` и `toString`. В «Полке» все DTO — record'ы.
</details>

<details><summary>7. Что появилось в Java 8, 11, 17 и 21?</summary>

![Java 8 — лямбды и Stream. Java 11 — HTTP Client. Java 17 — sealed-типы. Java 21 — виртуальные потоки.](../illustrations/java-core/otvet-7-chto-poyavilos-v-java-8-11-17-i-21.svg)

- **Java 8** (2014): лямбды, Stream API, `Optional`, новый API дат (`java.time`: `LocalDateTime`, `Clock`), методы по умолчанию в интерфейсах.
- **Java 11** (LTS): `var` в лямбдах, новые методы строк (`isBlank`, `strip`, `lines`), стандартный `HttpClient`.
- **Java 17** (LTS): `record`, текстовые блоки `"""`, `switch`-выражения, `instanceof` с приведением (`if (obj instanceof Book b)`), `sealed`-классы.
- **Java 21** (LTS): **виртуальные потоки**, сопоставление с образцом в `switch`, `record`-паттерны, `SequencedCollection` (`getFirst()`, `getLast()`).

`var` (Java 10) — локальная переменная с выводом типа: `var loans = new ArrayList<Loan>();`.
</details>

<details><summary>8. Зачем появился пакет java.time?</summary>

![LocalDate — календарная дата. Instant — момент на шкале времени. Duration — промежуток времени.](../illustrations/java-core/otvet-8-zachem-poyavilsya-paket-java-time.svg)

Старые `Date` и `Calendar` изменяемые, непотокобезопасные и неудобные. `java.time` — неизменяемые и понятные классы: `LocalDate`, `LocalDateTime`, `Instant`, `Duration`, `Clock`. В «Полке»: `Duration.ofDays(14)` — срок выдачи, `LocalDateTime.now(clock)` — текущее время из внедрённых часов.
</details>

## Часть 6. JVM и память (день 6)

![Кадр стека — локальная ссылка → Куча — объект книги → GC — освобождает недостижимые объекты.](../illustrations/java-core/chast-6-jvm-i-pamyat-den-6.svg)

<details><summary>1. Чем отличаются JDK, JRE и JVM?</summary>

![JDK — инструменты разработки. JRE — среда выполнения. JVM — исполнение байт-кода.](../illustrations/java-core/otvet-1-chem-otlichayutsya-jdk-jre-i-jvm.svg)

JVM выполняет байт-код; JRE = JVM + стандартные библиотеки, нужна для запуска программ; JDK = JRE + инструменты разработчика (компилятор `javac` и др.), нужен для разработки.
</details>

<details><summary>2. Что хранится в стеке, а что в куче?</summary>

![Кадр стека — локальная ссылка → Куча — объект книги → GC — освобождает недостижимые объекты.](../illustrations/java-core/chast-6-jvm-i-pamyat-den-6.svg)

**Стек** — у каждого потока свой: вызовы методов, локальные переменные-примитивы и ссылки на объекты. Освобождается сам при выходе из метода. **Куча** (heap) — общая для всех потоков память, где живут все объекты (`new ...`). Её чистит сборщик мусора.

`int count = 3` в методе — в стеке; `Book book = new Book(...)` — ссылка `book` в стеке, сам объект — в куче.
</details>

<details><summary>3. Как работает сборщик мусора (GC)?</summary>

![GC roots — начальные ссылки → Обход — найти достижимые объекты → Сборка — освободить недостижимые.](../illustrations/java-core/otvet-3-kak-rabotaet-sborshchik-musora-gc.svg)

Он находит объекты, до которых нельзя «дотянуться» по ссылкам от «корней» (локальные переменные активных методов, статические поля), и освобождает их память. Куча поделена на поколения: большинство объектов «умирает молодыми», поэтому молодое поколение чистится часто и быстро, а долгоживущие объекты переезжают в старое поколение и проверяются реже. Популярные сборщики: G1 (по умолчанию), ZGC.
</details>

<details><summary>4. Бывают ли в Java утечки памяти?</summary>

![Долгоживущий список — продолжает хранить ссылку → Ненужный объект — остаётся достижимым → Куча — занято всё больше памяти.](../illustrations/java-core/otvet-4-byvayut-li-v-java-utechki-pamyati.svg)

Да, хотя есть GC. Утечка — когда объекты больше не нужны, но на них ещё есть ссылки, и GC не может их удалить. Типичный пример: объекты копятся в `static`-коллекции (кэше), которую никто не чистит. Итог — `OutOfMemoryError`.
</details>

<details><summary>5. Чем OutOfMemoryError отличается от StackOverflowError?</summary>

![OutOfMemoryError — не хватает памяти. StackOverflowError — слишком глубокий стек вызовов.](../illustrations/java-core/otvet-5-chem-outofmemoryerror-otlichaetsya-ot-stackoverflowerror.svg)

`OutOfMemoryError` — закончилась память в куче: слишком много живых объектов или утечка. `StackOverflowError` — переполнился стек потока, обычно из-за бесконечной или слишком глубокой рекурсии.
</details>

<details><summary>6. Что такое JIT-компилятор?</summary>

![Байт-код — выполняется JVM → Горячий метод — JIT компилирует → Машинный код — выполняется процессором.](../illustrations/java-core/otvet-6-chto-takoe-jit-kompilyator.svg)

Часть JVM, которая во время работы программы компилирует часто выполняемый («горячий») байт-код в машинный код процессора. Поэтому Java-приложение «разогревается» и со временем работает быстрее.
</details>

<details><summary>7. Что делает ClassLoader?</summary>

![Имя класса — нужен Book → ClassLoader — загружает байт-код → JVM — класс доступен программе.](../illustrations/java-core/otvet-7-chto-delaet-classloader.svg)

Загружает классы в JVM по мере необходимости: находит `.class`-файл в classpath (папках и jar-ах), читает его и создаёт описание класса в памяти. Загрузчиков несколько (для системных классов, для приложения), они работают по принципу «сначала спроси родителя».
</details>

## Часть 7. Многопоточность (день 7)

![Два потока — общий счётчик → Одновременная запись — возможно потерять изменение → AtomicInteger — атомарный инкремент.](../illustrations/java-core/chast-7-mnogopotochnost-den-7.svg)

<details><summary>1. Чем процесс отличается от потока?</summary>

![Процесс — своё адресное пространство. Потоки процесса — общая куча и отдельные стеки.](../illustrations/java-core/otvet-1-chem-protsess-otlichaetsya-ot-potoka.svg)

Процесс — запущенная программа со своей памятью. Поток — «нить» выполнения внутри процесса. У всех потоков процесса общая куча, но у каждого свой стек. Tomcat обрабатывает каждый HTTP-запрос в отдельном потоке, поэтому много пользователей обслуживаются одновременно.
</details>

<details><summary>2. Как создать поток?</summary>

![Runnable — описать работу → start() — запустить поток → run — работа в новом потоке.](../illustrations/java-core/otvet-2-kak-sozdat-potok.svg)

Унаследоваться от `Thread` или передать `Runnable`: `new Thread(() -> ...).start()`. На практике потоки вручную почти не создают, а используют **пул потоков** через `ExecutorService`: `Executors.newFixedThreadPool(10)`. Пул переиспользует потоки и ограничивает их число. Важно: запускать поток нужно методом `start()`, а не `run()` — `run()` просто выполнит код в текущем потоке.
</details>

<details><summary>3. Что такое состояние гонки (race condition)?</summary>

![Два потока — общий счётчик → Одновременная запись — возможно потерять изменение → AtomicInteger — атомарный инкремент.](../illustrations/java-core/chast-7-mnogopotochnost-den-7.svg)

Результат зависит от того, в каком порядке потоки выполнились. Классика: два потока одновременно делают `count++` — это три шага (прочитать, прибавить, записать), и одно увеличение теряется. Пример из «Полки»: два читателя одновременно берут последний экземпляр — оба прочитали «свободно 1», оба записали выдачу. Решения — синхронизация, атомарные операции, блокировки в базе.
</details>

<details><summary>4. Что делает synchronized?</summary>

![Общий монитор — захват блокировки → Критическая секция — один поток за раз → Выход — освобождение монитора.](../illustrations/java-core/otvet-4-chto-delaet-synchronized.svg)

Позволяет выполнять блок кода только одному потоку за раз: поток захватывает «монитор» объекта, остальные ждут. Заодно гарантирует, что изменения, сделанные внутри блока, будут видны другим потокам. Минус — потоки ждут друг друга, поэтому синхронизированный участок должен быть маленьким.
</details>

<details><summary>5. Что делает volatile?</summary>

![volatile — обеспечивает видимость записи. count++ — несколько операций, нужна атомарность.](../illustrations/java-core/otvet-5-chto-delaet-volatile.svg)

Гарантирует **видимость**: запись в `volatile`-поле сразу видна всем потокам (без неё поток может работать со своей устаревшей копией значения). Но **атомарности** не даёт: `volatile int count; count++` всё равно небезопасен. Типичное использование — флаг остановки `volatile boolean running`.
</details>

<details><summary>6. Что такое атомарные классы?</summary>

![AtomicInteger — общий счётчик → incrementAndGet — атомарное изменение → Результат — обновления сохраняются.](../illustrations/java-core/otvet-6-chto-takoe-atomarnye-klassy.svg)

`AtomicInteger`, `AtomicLong` и другие из `java.util.concurrent.atomic`: операции вроде `incrementAndGet()` выполняются атомарно без `synchronized` (через специальные инструкции процессора). Подходят для счётчиков, к которым обращаются из многих потоков.
</details>

<details><summary>7. Что такое deadlock?</summary>

![Поток A — держит X и ждёт Y. Поток B — держит Y и ждёт X.](../illustrations/java-core/otvet-7-chto-takoe-deadlock.svg)

Взаимная блокировка: поток 1 держит ресурс A и ждёт B, поток 2 держит B и ждёт A — оба ждут вечно. Как избежать: всегда захватывать ресурсы в одном и том же порядке, использовать таймауты, держать блокировки как можно меньше.
</details>

<details><summary>8. Потокобезопасны ли бины Spring?</summary>

![Singleton-сервис — один экземпляр. Локальные данные — у каждого вызова свои. Изменяемое поле — требует синхронизации.](../illustrations/java-core/otvet-8-potokobezopasny-li-biny-spring.svg)

Бины по умолчанию singleton: один объект обслуживает все запросы, которые идут в разных потоках. Поэтому бин должен быть **без изменяемого состояния**: только `final`-поля с зависимостями, а данные запроса — в локальных переменных и параметрах методов. Все сервисы «Полки» так и устроены. Если сохранить данные пользователя в поле сервиса, запросы разных пользователей перепутаются.
</details>

<details><summary>9. Какие коллекции безопасны для многопоточности?</summary>

![ConcurrentHashMap — параллельный доступ по ключу. CopyOnWriteArrayList — копия массива при записи.](../illustrations/java-core/otvet-9-kakie-kollektsii-bezopasny-dlya-mnogopotochnosti.svg)

Из пакета `java.util.concurrent`: `ConcurrentHashMap` (вместо `HashMap`), `CopyOnWriteArrayList`, очереди `BlockingQueue`. Старые `Hashtable`, `Vector` и `Collections.synchronizedMap` тоже безопасны, но медленнее: блокируют всю коллекцию целиком.
</details>

<details><summary>10. Что такое виртуальные потоки в Java 21?</summary>

![Виртуальный поток — выполняет задачу → Ожидание ввода — может освободить поток ОС → Готовность — JVM продолжает работу.](../illustrations/java-core/otvet-10-chto-takoe-virtual-nye-potoki-v-java-21.svg)

Лёгкие потоки, которыми управляет сама JVM, а не операционная система. Их можно создавать миллионами: пока виртуальный поток ждёт (ответа базы, сети), он не занимает поток ОС. Это упрощает серверный код, который много ждёт ввода-вывода: можно писать обычный блокирующий код и обслуживать огромное число одновременных запросов.
</details>

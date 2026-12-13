package tgbot;

import java.util.List;

/** Логика диалога: принимает сообщение пользователя и формирует ответ бота. */
public class BotLogic {
    /** Текст приветствия. */
    private static final String START_TEXT = "Это бот для хранения личных рецептов.\nСписок команд: /help.";
    /** Текст справки. */
    private static final String HELP_TEXT = """
            Как пользоваться ботом:
            /add <название> - добавить рецепт
            /list [категория] - список рецептов (всех или одной категории)
            /categories - показать ваши категории
            /recipe <id> - показать рецепт
            /edit <id> - изменить рецепт
            /delete <id> - удалить рецепт
            /help - показать эту инструкцию

            Ингредиенты пишите через запятую или с новой строки.
            Дробные числа можно писать и через запятую, и через точку.
            При добавлении рецепта укажите категорию или «-», если категория не нужна.
            При изменении «-» оставляет категорию прежней, а «нет» убирает её.""";

    /** Состояния диалогов пользователей. */
    private final SessionStorage sessions;
    /** Хранилище рецептов. */
    private final RecipeRepository recipes;
    /** Чтение ингредиентов из текста. */
    private final IngredientReader reader;

    /**
     * Создаёт логику бота с заданными зависимостями.
     *
     * @param sessions хранилище состояний диалогов
     * @param recipes хранилище рецептов
     * @param reader чтение ингредиентов
     */
    public BotLogic(SessionStorage sessions, RecipeRepository recipes, IngredientReader reader) {
        this.sessions = sessions;
        this.recipes = recipes;
        this.reader = reader;
    }

    /**
     * Обрабатывает сообщение пользователя: команда начинает новое действие,
     * обычный текст воспринимается как ответ на текущий шаг диалога.
     *
     * @param chatId идентификатор чата
     * @param text текст сообщения
     * @return ответ бота
     */
    public String handle(long chatId, String text) {
        DialogSession session = sessions.get(chatId);
        String message = text.trim();
        if (message.startsWith("/")) {
            session.reset();
            return handleCommand(chatId, session, message);
        }
        return handleStep(chatId, session, message);
    }

    /** Выполняет команду. */
    private String handleCommand(long chatId, DialogSession session, String message) {
        String[] parts = message.split("\\s+", 2);
        String argument = parts.length > 1 ? parts[1].trim() : "";
        return switch (parts[0]) {
            case "/start" -> START_TEXT;
            case "/help" -> HELP_TEXT;
            case "/add" -> startAdd(chatId, session, argument);
            case "/list" -> list(chatId, argument);
            case "/categories" -> categories(chatId);
            case "/recipe" -> show(chatId, argument);
            case "/edit" -> startEdit(chatId, session, argument);
            case "/delete" -> delete(chatId, argument);
            default -> "Неизвестная команда. Список команд: /help";
        };
    }

    /** Обрабатывает ответ пользователя на текущем шаге диалога. */
    private String handleStep(long chatId, DialogSession session, String text) {
        return switch (session.getStep()) {
            case ADD_CATEGORY -> receiveCategory(session, text);
            case ADD_INGREDIENTS -> receiveIngredients(session, text);
            case ADD_INSTRUCTION -> receiveInstruction(chatId, session, text);
            case EDIT_NAME -> receiveEditedName(chatId, session, text);
            case EDIT_CATEGORY -> receiveEditedCategory(chatId, session, text);
            case EDIT_INGREDIENTS -> receiveEditedIngredients(chatId, session, text);
            case EDIT_INSTRUCTION -> receiveEditedInstruction(chatId, session, text);
            case IDLE -> "Не понял. Список команд: /help";
        };
    }

    /** Начинает добавление рецепта. */
    private String startAdd(long chatId, DialogSession session, String name) {
        if (name.isEmpty()) {
            return "Укажите название: /add <название>";
        }
        Recipe existing = recipes.findByName(chatId, name);
        if (existing != null) {
            return "Рецепт «" + existing.getName() + "» уже есть в вашей книге (ID: "
                    + existing.getId() + "). Чтобы создать новый, выберите другое название "
                    + "или сначала удалите старый командой /delete <id>.";
        }
        session.startAdd(name);
        return "Укажите категорию рецепта (например, супы) или «-», чтобы добавить без категории."
                + existingCategories(chatId);
    }

    /** Принимает категорию нового рецепта. */
    private String receiveCategory(DialogSession session, String text) {
        session.setCategory(text.equals("-") ? "" : normalizeCategory(text));
        return "Укажите ингредиенты через запятую.";
    }

    /** Приводит категорию к нижнему регистру и схлопывает лишние пробелы. */
    private String normalizeCategory(String text) {
        return text.trim().replaceAll("\\s+", " ").toLowerCase();
    }

    /** Принимает ингредиенты нового рецепта. */
    private String receiveIngredients(DialogSession session, String text) {
        List<String> ingredients = reader.read(text);
        if (ingredients.isEmpty()) {
            return "Не вижу ингредиентов. Укажите их через запятую.";
        }
        session.setIngredients(ingredients);
        return "Введите инструкцию приготовления.";
    }

    /** Принимает инструкцию и сохраняет новый рецепт. */
    private String receiveInstruction(long chatId, DialogSession session, String text) {
        Recipe recipe = recipes.add(chatId, session.getDraftName(), session.getDraftCategory(),
                session.getDraftIngredients(), text);
        session.reset();
        return "Рецепт «" + recipe.getName() + "» сохранён.";
    }

    /** Показывает список рецептов: все или только одной категории. */
    private String list(long chatId, String categoryText) {
        if (categoryText.isEmpty()) {
            List<Recipe> all = recipes.findAll(chatId);
            if (all.isEmpty()) {
                return "У вас пока нет рецептов. Добавьте первый командой /add <название>.";
            }
            return formatList("Ваши рецепты:", all);
        }
        String category = normalizeCategory(categoryText);
        List<Recipe> found = recipes.findByCategory(chatId, category);
        if (found.isEmpty()) {
            return "В категории «" + category + "» нет рецептов." + existingCategories(chatId);
        }
        return formatList("Рецепты категории «" + category + "»:", found);
    }

    /** Показывает все категории пользователя. */
    private String categories(long chatId) {
        List<String> all = recipes.findCategories(chatId);
        if (all.isEmpty()) {
            return "Категорий пока нет. Укажите категорию при добавлении рецепта.";
        }
        return "Ваши категории: " + String.join(", ", all)
                + "\nРецепты одной категории: /list <категория>";
    }

    /** Возвращает строку со списком категорий для подсказки или пустую строку, если их нет. */
    private String existingCategories(long chatId) {
        List<String> all = recipes.findCategories(chatId);
        return all.isEmpty() ? "" : "\nЕсть категории: " + String.join(", ", all);
    }

    /** Собирает строку: заголовок и рецепты по одному в строке. */
    private String formatList(String title, List<Recipe> list) {
        StringBuilder builder = new StringBuilder(title);
        for (Recipe recipe : list) {
            builder.append("\n").append(recipe.getId()).append(". ").append(recipe.getName());
        }
        return builder.toString();
    }

    /** Показывает подробную информацию о рецепте. */
    private String show(long chatId, String idText) {
        if (idText.isEmpty()) {
            return "Укажите ID рецепта: /recipe <id>";
        }
        Recipe recipe = findOwn(chatId, idText);
        if (recipe == null) {
            return notFound(idText);
        }
        String own = recipe.getCategory();
        String category = own == null || own.isEmpty() ? "" : "\nКатегория: " + own;
        return recipe.getId() + ". " + recipe.getName() + category
                + "\nИнгредиенты: " + String.join(", ", recipe.getIngredients())
                + "\nИнструкция: " + recipe.getInstruction();
    }

    /** Удаляет рецепт пользователя. */
    private String delete(long chatId, String idText) {
        if (idText.isEmpty()) {
            return "Укажите ID рецепта: /delete <id>";
        }
        Recipe found = findOwn(chatId, idText);
        if (found == null) {
            return notFound(idText);
        }
        recipes.remove(chatId, found.getId());
        return "Рецепт «" + found.getName() + "» удалён.";
    }

    /** Начинает редактирование рецепта. */
    private String startEdit(long chatId, DialogSession session, String idText) {
        if (idText.isEmpty()) {
            return "Укажите ID рецепта: /edit <id>";
        }
        Recipe found = findOwn(chatId, idText);
        if (found == null) {
            return notFound(idText);
        }
        session.startEdit(found.getId());
        return "Введите новое название или «-», чтобы оставить прежнее.";
    }

    /** Принимает новое название рецепта. */
    private String receiveEditedName(long chatId, DialogSession session, String text) {
        Recipe recipe = recipes.find(chatId, session.getEditedId());
        if (recipe == null) {
            session.reset();
            return "Рецепт больше не существует. Редактирование отменено.";
        }
        String name = text.equals("-") ? recipe.getName() : text;
        Recipe sameName = recipes.findByName(chatId, name);
        if (sameName != null && sameName.getId() != recipe.getId()) {
            return "Рецепт «" + name + "» уже есть в вашей книге (ID: " + sameName.getId()
                    + "). Введите другое название или «-».";
        }
        session.setEditedName(name);
        return "Введите новую категорию, «-», чтобы оставить прежнюю, или «нет», чтобы убрать категорию."
                + existingCategories(chatId);
    }

    /** Принимает новую категорию рецепта. */
    private String receiveEditedCategory(long chatId, DialogSession session, String text) {
        Recipe recipe = recipes.find(chatId, session.getEditedId());
        if (recipe == null) {
            session.reset();
            return "Рецепт больше не существует. Редактирование отменено.";
        }
        String category;
        if (text.equals("-")) {
            category = recipe.getCategory();
        } else if (text.equalsIgnoreCase("нет")) {
            category = "";
        } else {
            category = normalizeCategory(text);
        }
        session.setEditedCategory(category);
        return "Укажите ингредиенты через запятую или «-», чтобы оставить прежние.";
    }

    /** Принимает новые ингредиенты рецепта. */
    private String receiveEditedIngredients(long chatId, DialogSession session, String text) {
        Recipe recipe = recipes.find(chatId, session.getEditedId());
        if (recipe == null) {
            session.reset();
            return "Рецепт больше не существует. Редактирование отменено.";
        }
        List<String> ingredients = text.equals("-") ? recipe.getIngredients() : reader.read(text);
        if (ingredients.isEmpty()) {
            return "Не вижу ингредиентов. Укажите их через запятую или «-».";
        }
        session.setEditedIngredients(ingredients);
        return "Введите инструкцию приготовления или «-», чтобы оставить прежнюю.";
    }

    /** Принимает новую инструкцию и сохраняет изменения. */
    private String receiveEditedInstruction(long chatId, DialogSession session, String text) {
        Recipe recipe = recipes.find(chatId, session.getEditedId());
        if (recipe == null) {
            session.reset();
            return "Рецепт больше не существует. Редактирование отменено.";
        }
        String instruction = text.equals("-") ? recipe.getInstruction() : text;
        String name = session.getDraftName();
        recipes.update(chatId, recipe.getId(), name, session.getDraftCategory(),
                session.getDraftIngredients(), instruction);
        session.reset();
        return "Рецепт «" + name + "» обновлён.";
    }

    /** Ищет рецепт только среди рецептов этого пользователя, null если ID не число или рецепта нет. */
    private Recipe findOwn(long chatId, String idText) {
        try {
            return recipes.find(chatId, Integer.parseInt(idText));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Формирует сообщение о ненайденном рецепте. */
    private String notFound(String idText) {
        return "Рецепт с ID " + idText + " не найден.";
    }
}
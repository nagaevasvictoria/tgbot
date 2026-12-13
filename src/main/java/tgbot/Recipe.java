package tgbot;

import java.util.List;

/**
 * Рецепт пользователя.
 */
public class Recipe {

    /** Уникальный идентификатор рецепта. */
    private final int id;

    /** Название рецепта. */
    private final String name;

    /** Категория блюда, например «супы». Пустая строка, если не указана. */
    private final String category;

    /** Список ингредиентов. */
    private final List<String> ingredients;

    /** Инструкция приготовления. */
    private final String instruction;

    /**
     * Создаёт рецепт с заданными данными.
     *
     * @param id идентификатор рецепта
     * @param name название
     * @param category категория блюда, пустая строка если не указана
     * @param ingredients ингредиенты
     * @param instruction инструкция приготовления
     */
    public Recipe(int id, String name, String category, List<String> ingredients, String instruction) {
        this.id = id;
        this.name = name;
        this.category = category;
        this.ingredients = List.copyOf(ingredients);
        this.instruction = instruction;
    }

    /**
     * @return идентификатор рецепта
     */
    public int getId() {
        return id;
    }

    /**
     * @return название рецепта
     */
    public String getName() {
        return name;
    }

    /**
     * Старые рецепты из файла не содержат категории, для них Gson оставляет null,
     * поэтому здесь null превращается в пустую строку.
     *
     * @return категория рецепта, пустая строка если не указана
     */
    public String getCategory() {
        return category == null ? "" : category; }

    /**
     * @return ингредиенты рецепта
     */
    public List<String> getIngredients() {
        return ingredients;
    }

    /**
     * @return инструкция приготовления
     */
    public String getInstruction() {
        return instruction;
    }
}
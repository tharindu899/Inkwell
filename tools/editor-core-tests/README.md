Standalone checks for `app/src/main/java/com/inkwell/notes/editor/` (pure Kotlin, no Android needed).

    E=app/src/main/java/com/inkwell/notes/editor
    kotlinc $E/Model.kt $E/Marks.kt $E/Html.kt $E/HtmlImport.kt $E/HtmlExport.kt $E/Ops.kt -d core.jar
    kotlinc tools/editor-core-tests/EditorCoreTest.kt -cp core.jar -d test.jar
    java -cp core.jar:test.jar:<kotlin-stdlib.jar> EditorCoreTestKt

Prints `ALL PASSED` when everything is fine.

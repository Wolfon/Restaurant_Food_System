package com.restaurant.inventory;

import org.jline.utils.NonBlocking;
import org.jline.utils.NonBlockingReader;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConsoleUITest {

    @Test
    void scriptedAdminFlowAddsAndDisplaysFoodItemWithPausePrompts() {
        Inventory inventory = new Inventory(new InMemoryInventoryRepository());
        AuthService auth = AuthService.createDefault();

        String input = String.join("\n",
                "1",
                "admin",
                "admin123",
                "1",
                "1",
                "Chicken",
                "Meat",
                "kg",
                "5",
                "",
                "4",
                "",
                "0",
                "",
                "0") + "\n";

        ByteArrayOutputStream outBytes = new ByteArrayOutputStream();
        Scanner scanner = new Scanner(new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8)));
        ConsoleUI ui = new ConsoleUI(inventory, auth, scanner, new PrintStream(outBytes, true, StandardCharsets.UTF_8));

        ui.start();

        assertEquals(1, inventory.getFoodItemList().size());
        assertEquals("Chicken", inventory.findFoodItem(1).orElseThrow().getItemName());

        String output = outBytes.toString(StandardCharsets.UTF_8);
        assertFalse(output.contains("\033["));
        assertTrue(output.contains("Chicken successfully added!"));
        assertTrue(output.contains("FOOD INVENTORY"));
        assertTrue(output.contains("Usable Stock"));
        assertTrue(output.contains("Unit"));
        assertTrue(output.contains("| Chicken"));
        assertTrue(output.contains("LOW STOCK"));
        assertTrue(output.contains("Press Enter to continue..."));
        assertTrue(output.contains("Thank you for using the system!"));
    }

    @Test
    void invalidCredentialsDisplayErrorPauseAndExitCleanly() {
        Inventory inventory = new Inventory(new InMemoryInventoryRepository());
        AuthService auth = AuthService.createDefault();

        String input = String.join("\n",
                "1",
                "admin",
                "wrongpass",
                "",
                "0") + "\n";

        ByteArrayOutputStream outBytes = new ByteArrayOutputStream();
        Scanner scanner = new Scanner(new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8)));
        ConsoleUI ui = new ConsoleUI(inventory, auth, scanner, new PrintStream(outBytes, true, StandardCharsets.UTF_8));

        ui.start();

        String output = outBytes.toString(StandardCharsets.UTF_8);
        assertTrue(output.contains("Invalid credentials for selected role!"));
        assertTrue(output.contains("Press Enter to continue..."));
        assertTrue(output.contains("Thank you for using the system!"));
    }

    @Test
    void suddenEndOfInputExitsGracefullyWithoutException() {
        Inventory inventory = new Inventory(new InMemoryInventoryRepository());
        AuthService auth = AuthService.createDefault();

        String input = "1\nadmin\n";
        ByteArrayOutputStream outBytes = new ByteArrayOutputStream();
        Scanner scanner = new Scanner(new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8)));
        ConsoleUI ui = new ConsoleUI(inventory, auth, scanner, new PrintStream(outBytes, true, StandardCharsets.UTF_8));

        assertDoesNotThrow(ui::start);
        assertTrue(outBytes.toString(StandardCharsets.UTF_8).contains("Input stream closed."));
    }

    @Test
    void maskedPasswordPrintsOneStarPerCharacterOnEnter() throws Exception {
        ByteArrayOutputStream outBytes = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(outBytes, true, StandardCharsets.UTF_8);
        NonBlockingReader reader = NonBlocking.nonBlocking("test", new StringReader("admin123\r"));

        String password = ConsoleUI.readMaskedChars(reader, out);

        assertEquals("admin123", password);
        assertEquals("********" + System.lineSeparator(), outBytes.toString(StandardCharsets.UTF_8));
    }

    @Test
    void maskedPasswordHandlesBackspaceAndIgnoresBackspaceOnEmptyBuffer() throws Exception {
        ByteArrayOutputStream outBytes = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(outBytes, true, StandardCharsets.UTF_8);
        NonBlockingReader reader = NonBlocking.nonBlocking(
                "test",
                new StringReader("\b" + (char) 127 + "ab\bc" + (char) 127 + "d\n"));

        String password = ConsoleUI.readMaskedChars(reader, out);

        assertEquals("ad", password);
        assertEquals("**\b \b*\b \b*" + System.lineSeparator(), outBytes.toString(StandardCharsets.UTF_8));
    }

    @Test
    void maskedPasswordThrowsEndOfInputOnEofAndCtrlC() {
        ByteArrayOutputStream outBytes = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(outBytes, true, StandardCharsets.UTF_8);

        NonBlockingReader eofReader = NonBlocking.nonBlocking("eof", new StringReader("abc"));
        assertThrows(ConsoleUI.EndOfInputException.class, () -> ConsoleUI.readMaskedChars(eofReader, out));

        NonBlockingReader ctrlCReader = NonBlocking.nonBlocking("ctrlc", new StringReader("ab" + (char) 3));
        assertThrows(ConsoleUI.EndOfInputException.class, () -> ConsoleUI.readMaskedChars(ctrlCReader, out));
    }
}

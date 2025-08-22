package io.camunda.demo.dmn.converter;

import java.io.File;
import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.camunda.bpm.model.dmn.Dmn;
import org.camunda.bpm.model.dmn.DmnModelException;
import org.camunda.bpm.model.dmn.DmnModelInstance;
import org.camunda.bpm.model.dmn.HitPolicy;
import org.camunda.bpm.model.dmn.instance.Decision;
import org.camunda.bpm.model.dmn.instance.DecisionTable;
import org.camunda.bpm.model.dmn.instance.Definitions;
import org.camunda.bpm.model.dmn.instance.Input;
import org.camunda.bpm.model.dmn.instance.InputEntry;
import org.camunda.bpm.model.dmn.instance.InputExpression;
import org.camunda.bpm.model.dmn.instance.Output;
import org.camunda.bpm.model.dmn.instance.OutputEntry;
import org.camunda.bpm.model.dmn.instance.Rule;
import org.camunda.bpm.model.dmn.instance.Text;
import org.camunda.feel.FeelEngine;
import org.camunda.feel.FeelEngine.Failure;
import org.camunda.feel.impl.SpiServiceLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import scala.util.Either;

public class DmnValidator {

    private static final Logger log = LoggerFactory.getLogger(DmnValidator.class);

    public static void validateComprehensiveDmn() {
        try {
            File faultyDmnFile = new File("./src/main/resources/GeneratedDmn.dmn");

            if (!faultyDmnFile.exists()) {
                log.error("DMN file not found: {}", faultyDmnFile.getAbsolutePath());
                return;
            }

            log.info("=== Starting Comprehensive DMN Validation ===");

            // Step 1: Try to read the DMN file
            DmnModelInstance dmnModel = readDmnFile(faultyDmnFile);
            if (dmnModel == null) {
                return; // Failed to read, errors already logged
            }

            // Step 2: Validate DMN model structure
            validateDmnModelStructure(dmnModel);

            // Step 3: Validate business logic
            validateBusinessLogic(dmnModel);

            // Step 4: Validate FEEL expressions
            validateFeelExpressions(dmnModel);

            // Step 5: Check for duplicate IDs
            validateUniqueIds(dmnModel);

            log.info("=== DMN Validation Complete ===");

        } catch (Exception e) {
            log.error("Unexpected error during validation: {}", e.getMessage(), e);
        }
    }

    private static DmnModelInstance readDmnFile(File dmnFile) {
        try {
            log.info("Reading DMN file: {}", dmnFile.getName());
            DmnModelInstance dmnModel = Dmn.readModelFromFile(dmnFile);
            log.info("✓ Successfully read DMN file");
            return dmnModel;

        } catch (DmnModelException e) {
            log.error("✗ Failed to read DMN file - Invalid XML structure: {}", e.getMessage());

            // Common XML issues that cause this error:
            if (e.getMessage().contains("rulez")) {
                log.error("  → Found invalid element name 'rulez', should be 'rule'");
            }
            if (e.getMessage().contains("Duplicate")) {
                log.error("  → Found duplicate IDs in the DMN file");
            }

            return null;
        } catch (Exception e) {
            log.error("✗ Unexpected error reading DMN file: {}", e.getMessage(), e);
            return null;
        }
    }

    private static void validateDmnModelStructure(DmnModelInstance dmnModel) {
        log.info("Validating DMN model structure...");

        try {
            Dmn.validateModel(dmnModel);
            log.info("✓ DMN model structure is valid");
        } catch (Exception e) {
            log.error("✗ DMN model structure validation failed: {}", e.getMessage());
        }
    }

    private static void validateBusinessLogic(DmnModelInstance dmnModel) {
        log.info("Validating business logic...");

        Collection<Decision> decisions = dmnModel.getModelElementsByType(Decision.class);

        for (Decision decision : decisions) {
            log.info("Validating decision: {}", decision.getName());

            Collection<DecisionTable> decisionTables = decision.getChildElementsByType(DecisionTable.class);

            for (DecisionTable table : decisionTables) {
                validateDecisionTable(table);
            }
        }
    }

    private static void validateDecisionTable(DecisionTable table) {
        // Check hit policy
        if (table.getHitPolicy() == null) {
            log.warn("⚠ No hit policy specified, defaulting to UNIQUE");
        } else {
            log.info("✓ Hit policy: {}", table.getHitPolicy());
        }

        // Check inputs and outputs
        Collection<Input> inputs = table.getInputs();
        Collection<Output> outputs = table.getOutputs();
        Collection<Rule> rules = table.getRules();

        log.info("  Inputs: {}, Outputs: {}, Rules: {}",
                inputs.size(), outputs.size(), rules.size());

        // Validate each rule
        int ruleIndex = 1;
        for (Rule rule : rules) {
            validateRule(rule, ruleIndex, inputs.size(), outputs.size());
            ruleIndex++;
        }
    }

    private static void validateRule(Rule rule, int ruleIndex, int expectedInputs, int expectedOutputs) {
        log.info("  Validating Rule #{} (ID: {})", ruleIndex, rule.getId());

        Collection<InputEntry> inputEntries = rule.getInputEntries();
        Collection<OutputEntry> outputEntries = rule.getOutputEntries();

        // Check input/output entry count
        if (inputEntries.size() != expectedInputs) {
            log.error("    ✗ Rule has {} input entries, expected {}",
                    inputEntries.size(), expectedInputs);
        }

        if (outputEntries.size() != expectedOutputs) {
            log.error("    ✗ Rule has {} output entries, expected {}",
                    outputEntries.size(), expectedOutputs);
        }

        // Log rule content for review
        inputEntries.forEach(entry -> {
            String expression = entry.getText() != null ? entry.getText().getTextContent() : "null";
            log.info("    Input condition: '{}'", expression);

            // Check for semantic issues
            if (expression.contains("< 15") && ruleIndex == 1) {
                log.warn("    ⚠ Semantic issue: Temperature < 15 resulting in 'Warm' - consider reviewing logic");
            }
        });

        outputEntries.forEach(entry -> {
            String expression = entry.getText() != null ? entry.getText().getTextContent() : "null";
            log.info("    Output value: '{}'", expression);
        });
    }

    private static void validateFeelExpressions(DmnModelInstance dmnModel) {
        log.info("Validating FEEL expressions...");

        // Create FEEL engine
        FeelEngine engine = new FeelEngine.Builder()
                .valueMapper(SpiServiceLoader.loadValueMapper())
                .functionProvider(SpiServiceLoader.loadFunctionProvider())
                .build();

        // Test variables
        Map<String, Object> testVariables = Map.of(
                "temperature", 20,
                "x", 21
        );

        // Validate all input expressions
        Collection<InputEntry> inputEntries = dmnModel.getModelElementsByType(InputEntry.class);

        for (InputEntry entry : inputEntries) {
            if (entry.getText() != null) {
                String expression = entry.getText().getTextContent();
                if (expression != null && !expression.trim().isEmpty()) {
                    validateFeelExpression(engine, expression, testVariables);
                }
            }
        }
    }

    private static void validateFeelExpression(FeelEngine engine, String expression,
                                               Map<String, Object> variables) {
        log.info("Testing FEEL expression: '{}'", expression);

        Either<Failure, Object> result = engine.evalExpression(expression, variables);

        if (result.isRight()) {
            Object value = result.right().get();
            log.info("  ✓ Expression evaluates to: {}", value);
        } else {
            Failure failure = result.left().get();
            log.error("  ✗ FEEL expression failed: {}", failure.message());
        }
    }

    private static void validateUniqueIds(DmnModelInstance dmnModel) {
        log.info("Checking for duplicate IDs...");

        Set<String> allIds = new HashSet<>();
        Set<String> duplicateIds = new HashSet<>();

        // Check rule IDs
        Collection<Rule> rules = dmnModel.getModelElementsByType(Rule.class);
        for (Rule rule : rules) {
            String id = rule.getId();
            if (id != null) {
                if (!allIds.add(id)) {
                    duplicateIds.add(id);
                    log.error("  ✗ Duplicate rule ID found: {}", id);
                }
            }
        }

        // Check input entry IDs
        Collection<InputEntry> inputEntries = dmnModel.getModelElementsByType(InputEntry.class);
        for (InputEntry entry : inputEntries) {
            String id = entry.getId();
            if (id != null) {
                if (!allIds.add(id)) {
                    duplicateIds.add(id);
                    log.error("  ✗ Duplicate input entry ID found: {}", id);
                }
            }
        }

        // Check output entry IDs
        Collection<OutputEntry> outputEntries = dmnModel.getModelElementsByType(OutputEntry.class);
        for (OutputEntry entry : outputEntries) {
            String id = entry.getId();
            if (id != null) {
                if (!allIds.add(id)) {
                    duplicateIds.add(id);
                    log.error("  ✗ Duplicate output entry ID found: {}", id);
                }
            }
        }

        if (duplicateIds.isEmpty()) {
            log.info("  ✓ No duplicate IDs found");
        } else {
            log.error("  ✗ Found {} duplicate IDs: {}",
                    duplicateIds.size(),
                    String.join(", ", duplicateIds));
        }
    }

    /**
     * Creates a corrected version of the faulty DMN with proper structure and logic
     */
    public static void createCorrectedDmn() {
        log.info("Creating corrected DMN...");

        try {
            // Create a new DMN model instance
            DmnModelInstance correctedModel = Dmn.createEmptyModel();

            // Create definitions element
            Definitions definitions = correctedModel.newInstance(Definitions.class);
            definitions.setName("Corrected DRD");
            definitions.setNamespace("http://camunda.org/schema/1.0/dmn");
            definitions.setAttributeValueNs(
                    "http://camunda.org/schema/modeler/1.0", "modeler:executionPlatform", "Camunda Cloud");
            definitions.setAttributeValueNs(
                    "http://camunda.org/schema/modeler/1.0", "modeler:executionPlatformVersion", "8.6.0");
            correctedModel.setDocumentElement(definitions);

            // Create decision element
            Decision decision = correctedModel.newInstance(Decision.class);
            decision.setName("Corrected Temperature Decision");
            decision.setId("correctedTemperatureDecision");
            definitions.addChildElement(decision);

            // Create decision table element
            DecisionTable decisionTable = correctedModel.newInstance(DecisionTable.class);
            decisionTable.setHitPolicy(HitPolicy.UNIQUE); // Explicitly set hit policy
            decision.addChildElement(decisionTable);

            // Create input element
            Input input = correctedModel.newInstance(Input.class);
            input.setId("temperature_input");
            input.setLabel("Temperature");
            decisionTable.addChildElement(input);

            // Create input expression element
            InputExpression inputExpression = correctedModel.newInstance(InputExpression.class);
            inputExpression.setTypeRef("number");
            Text inputText = correctedModel.newInstance(Text.class);
            inputText.setTextContent("temperature");
            inputExpression.setText(inputText);
            input.addChildElement(inputExpression);

            // Create output element
            Output output = correctedModel.newInstance(Output.class);
            output.setName("climate");
            output.setLabel("Climate");
            output.setTypeRef("string");
            decisionTable.addChildElement(output);

            // Create corrected rules with proper logic and unique IDs
            createCorrectedRule(correctedModel, decisionTable, "< 15", "\"Cold\"", "coldRule");
            createCorrectedRule(correctedModel, decisionTable, ">= 15 and < 25", "\"Moderate\"", "moderateRule");
            createCorrectedRule(correctedModel, decisionTable, ">= 25", "\"Warm\"", "warmRule");

            // Write the corrected DMN model to file
            File correctedFile = new File("./src/main/resources/CorrectedDmn.dmn");
            Dmn.writeModelToFile(correctedFile, correctedModel);

            log.info("✓ Corrected DMN saved to: {}", correctedFile.getAbsolutePath());

            // Validate the corrected DMN to ensure it's properly formed
            validateCorrectedDmn(correctedFile);

        } catch (Exception e) {
            log.error("✗ Failed to create corrected DMN: {}", e.getMessage(), e);
        }
    }

    private static void createCorrectedRule(DmnModelInstance model, DecisionTable table,
                                            String inputCondition, String outputValue, String ruleId) {
        Rule rule = model.newInstance(Rule.class);
        rule.setId(ruleId);

        // Create input entry with unique ID
        InputEntry inputEntry = model.newInstance(InputEntry.class);
        inputEntry.setText(model.newInstance(Text.class));
        inputEntry.getText().setTextContent(inputCondition);
        inputEntry.setId("inputEntry_" + ruleId);
        rule.addChildElement(inputEntry);

        // Create output entry with unique ID
        OutputEntry outputEntry = model.newInstance(OutputEntry.class);
        outputEntry.setText(model.newInstance(Text.class));
        outputEntry.getText().setTextContent(outputValue);
        outputEntry.setId("outputEntry_" + ruleId);
        rule.addChildElement(outputEntry);

        table.addChildElement(rule);
    }

    private static void validateCorrectedDmn(File correctedFile) {
        try {
            log.info("Validating the corrected DMN file...");
            DmnModelInstance correctedModel = Dmn.readModelFromFile(correctedFile);
            Dmn.validateModel(correctedModel);
            log.info("✓ Corrected DMN validation successful");

            // Test FEEL expressions in the corrected DMN
            FeelEngine engine = new FeelEngine.Builder()
                    .valueMapper(SpiServiceLoader.loadValueMapper())
                    .functionProvider(SpiServiceLoader.loadFunctionProvider())
                    .build();

            Map<String, Object> testVariables = Map.of("temperature", 10);

            Collection<InputEntry> inputEntries = correctedModel.getModelElementsByType(InputEntry.class);
            for (InputEntry entry : inputEntries) {
                if (entry.getText() != null) {
                    String expression = entry.getText().getTextContent();
                    if (expression != null && !expression.trim().isEmpty()) {
                        Either<Failure, Object> result = engine.evalExpression(expression, testVariables);
                        if (result.isRight()) {
                            log.info("✓ Corrected expression '{}' evaluates to: {}", expression, result.right().get());
                        } else {
                            log.error("✗ Corrected expression '{}' failed: {}", expression, result.left().get().message());
                        }
                    }
                }
            }

        } catch (Exception e) {
            log.error("✗ Corrected DMN validation failed: {}", e.getMessage(), e);
        }
    }
}
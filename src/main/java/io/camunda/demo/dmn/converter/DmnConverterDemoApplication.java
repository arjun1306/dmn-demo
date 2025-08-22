package io.camunda.demo.dmn.converter;

import java.io.File;
import org.camunda.bpm.model.dmn.Dmn;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class DmnConverterDemoApplication {

    private static final Logger log = LoggerFactory.getLogger(DmnConverterDemoApplication.class);

    public static void main(String[] args) {
        SpringApplication.run(DmnConverterDemoApplication.class, args);

        try {
            // Create a valid DMN
            createDmn();

            // Validate the faulty DMN with comprehensive error detection
            // This will show validation errors but not crash the application
            DmnValidator.validateComprehensiveDmn();

            // Create a corrected version (with proper error handling)
//            createCorrectedDmnSafe();

        } catch (Exception e) {
            log.error("Application error: {}", e.getMessage(), e);
        }
    }

    private static void createDmn() {
        // Your existing createDmn() method with some fixes
        DmnModelInstance dmnModelInstance = Dmn.createEmptyModel();

        Definitions definitions = dmnModelInstance.newInstance(Definitions.class);
        definitions.setName("DRD");
        definitions.setNamespace("http://camunda.org/schema/1.0/dmn");
        definitions.setAttributeValueNs(
                "http://camunda.org/schema/modeler/1.0", "modeler:executionPlatform", "Camunda Cloud");
        definitions.setAttributeValueNs(
                "http://camunda.org/schema/modeler/1.0", "modeler:executionPlatformVersion", "8.6.0");
        dmnModelInstance.setDocumentElement(definitions);

        Decision decision = dmnModelInstance.newInstance(Decision.class);
        decision.setName("Sample Decision");
        decision.setId("sampleDecision");
        definitions.addChildElement(decision);

        DecisionTable decisionTable = dmnModelInstance.newInstance(DecisionTable.class);
        decisionTable.setHitPolicy(HitPolicy.UNIQUE); // Explicitly set hit policy
//        decisionTable.setAttributeValue("hitPolicy", "UNIQUE");
        decision.addChildElement(decisionTable);

        Input input = dmnModelInstance.newInstance(Input.class);
        input.setId("temperature");
        input.setLabel("Temperature");
        decisionTable.addChildElement(input);

        InputExpression inputExpression = dmnModelInstance.newInstance(InputExpression.class);
        inputExpression.setTypeRef("number");
        Text text = dmnModelInstance.newInstance(Text.class);
        text.setTextContent("temperature");
        inputExpression.setText(text);
        input.addChildElement(inputExpression);

        Output output = dmnModelInstance.newInstance(Output.class);
        output.setName("climate");
        output.setLabel("Climate");
        output.setTypeRef("string");
        decisionTable.addChildElement(output);

        // Create multiple rules with proper logic
        createRule(dmnModelInstance, decisionTable, "< 15", "\"Cold\"", "rule1");
        createRule(dmnModelInstance, decisionTable, ">= 15 and < 25", "\"Moderate\"", "rule2");
        createRule(dmnModelInstance, decisionTable, ">= 25", "\"Warm\"", "rule3");

        File file = new File("./src/main/resources/GeneratedDmn.dmn");
        Dmn.writeModelToFile(file, dmnModelInstance);

        log.info("✓ Valid DMN created: {}", file.getAbsolutePath());
    }

    private static void createRule(DmnModelInstance model, DecisionTable table,
                                   String inputCondition, String outputValue, String ruleId) {
        Rule rule = model.newInstance(Rule.class);
        rule.setId(ruleId);

        InputEntry inputEntry = model.newInstance(InputEntry.class);
        inputEntry.setText(model.newInstance(Text.class));
        inputEntry.getText().setTextContent(inputCondition);
        inputEntry.setId("inputEntry_" + ruleId);
        rule.addChildElement(inputEntry);

        OutputEntry outputEntry = model.newInstance(OutputEntry.class);
        outputEntry.setText(model.newInstance(Text.class));
        outputEntry.getText().setTextContent(outputValue);
        outputEntry.setId("outputEntry_" + ruleId);
        rule.addChildElement(outputEntry);

        table.addChildElement(rule);
    }
}
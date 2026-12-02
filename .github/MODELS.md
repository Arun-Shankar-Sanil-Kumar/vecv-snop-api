# Models — Model Ladder Template

## Overview

This file defines the model placement strategy for the multi-agent system. Models are assigned based on agent capabilities and requirements.

## Model Rungs

### Rung 1 (Highest)
**Purpose**: Complex reasoning for architecture and planning decisions
**Agents**: architect
**Model**: <!-- FILL: Your highest-capability model -->

### Rung 2 (One Up)
**Purpose**: Strong debugging and investigation capabilities
**Agents**: debugger
**Model**: <!-- FILL: Your debugging-optimized model -->

### Rung 3 (Base)
**Purpose**: Efficient execution for implementation and review
**Agents**: All other agents
**Model**: <!-- FILL: Your general-purpose model -->

## Model Selection Criteria

### Rung 1 Requirements
- Complex reasoning capabilities
- Architecture decision support
- Long-context understanding
- Multi-step planning

### Rung 2 Requirements
- Strong debugging capabilities
- Code analysis
- Root cause identification
- Investigation skills

### Rung 3 Requirements
- Efficient code generation
- Good understanding of codebase
- Fast response times
- Cost-effective

## Configuration

### Per-Agent Model Assignment
```yaml
models:
  orchestrator: <!-- FILL: Model for orchestrator -->
  architect: <!-- FILL: Model for architect -->
  coder: <!-- FILL: Model for coder -->
  debugger: <!-- FILL: Model for debugger -->
  researcher: <!-- FILL: Model for researcher -->
  reviewer: <!-- FILL: Model for reviewer -->
  reflector: <!-- FILL: Model for reflector -->
```

### Model Fallback Strategy
```yaml
fallback:
  primary: <!-- FILL: Primary model -->
  secondary: <!-- FILL: Secondary model -->
  tertiary: <!-- FILL: Tertiary model -->
```

## Cost Considerations

### Token Usage by Agent
- **High Usage**: coder, debugger (implementation and investigation)
- **Medium Usage**: architect, researcher (planning and documentation)
- **Low Usage**: reviewer, auditors (review and validation)

### Cost Optimization
1. Use Rung 3 for routine tasks
2. Reserve Rung 1 for complex decisions
3. Monitor token usage per agent
4. Adjust model placement based on usage patterns

## Performance Monitoring

### Metrics to Track
- Response time per agent
- Token usage per agent
- Task completion rate
- Error rate per model

### Optimization Opportunities
- Identify underutilized high-cost models
- Consider model downgrades for simple tasks
- Monitor for model capability gaps
- Track cost per task completion

## Platform-Specific Models

### GitHub Copilot CLI
```yaml
copilot_models:
  rung1: <!-- FILL: Copilot model for rung 1 -->
  rung2: <!-- FILL: Copilot model for rung 2 -->
  rung3: <!-- FILL: Copilot model for rung 3 -->
```

### Claude
```yaml
claude_models:
  rung1: <!-- FILL: Claude model for rung 1 -->
  rung2: <!-- FILL: Claude model for rung 2 -->
  rung3: <!-- FILL: Claude model for rung 3 -->
```

## Model Updates

### When to Update
- New model releases with better capabilities
- Cost changes affecting budget
- Performance issues with current models
- New agent requirements

### Update Process
1. Evaluate new model capabilities
2. Test with sample tasks
3. Update this file
4. Monitor performance
5. Adjust as needed

## Default Configuration

### Recommended Defaults
```yaml
defaults:
  rung1: <!-- FILL: Default rung 1 model -->
  rung2: <!-- FILL: Default rung 2 model -->
  rung3: <!-- FILL: Default rung 3 model -->
```

### Override Options
```yaml
overrides:
  enable_per_agent: false
  enable_platform_specific: false
  enable_fallback: true
```

## Usage Examples

### Simple Task
```
@coder implement user login
```
Uses Rung 3 model (efficient execution)

### Complex Task
```
@architect design microservices architecture
```
Uses Rung 1 model (complex reasoning)

### Investigation Task
```
@debugger investigate memory leak
```
Uses Rung 2 model (strong debugging)

## Troubleshooting

### Model Not Available
1. Check model configuration
2. Verify API keys
3. Check network connectivity
4. Review model availability status

### Poor Performance
1. Check model capabilities
2. Review task complexity
3. Consider model upgrade
4. Monitor token usage

### Cost Overruns
1. Review model placement
2. Check token usage per agent
3. Consider model downgrades
4. Optimize task complexity
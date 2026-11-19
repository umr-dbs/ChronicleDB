package de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter;

import de.umr.chronicledb.event.store.AggregatedEventStore;
import de.umr.chronicledb.event.store.event.SystemTimeEvent;
import de.umr.chronicledb.event.store.event.SystemTimeKey;
import de.umr.chronicledb.event.store.tabPlus.aggregation.EventAggregationOptimizer;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.EventAggregateCompiler;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.*;
import de.umr.chronicledb.event.store.tabPlus.ep.TABPlusEventStoreComponents;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.OutOfOrderStore;
import de.umr.chronicledb.event.store.secondaryIndex.SecondaryIndex;
import de.umr.chronicledb.index.storage.ContainerStorageConfig;
import de.umr.chronicledb.index.tabplus.base.AbstractTABPlusTree;
import de.umr.chronicledb.index.tabplus.base.TABPlusConfig;
import de.umr.event.schema.Attribute;
import de.umr.event.schema.EventSchema;
import de.umr.expressions.definition.atomic.IntConstant;
import de.umr.expressions.definition.atomic.Variable;
import de.umr.expressions.definition.logical.Not;
import de.umr.expressions.definition.predicate.Less;
import de.umr.jepc.v2.api.epa.Stream;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.util.Optional;
import java.util.Set;

public class FilterRegistryTest {

    protected TABPlusEventStoreComponents store = null;

    @Before
    public void setup() {
        this.store = new TABPlusEventStoreComponents() {

            final EventSchema schema = new EventSchema(
                    new Attribute("Bool", Attribute.DataType.BOOLEAN),
                    new Attribute("Byte", Attribute.DataType.BYTE),
                    new Attribute("Short", Attribute.DataType.SHORT),
                    new Attribute("Int", Attribute.DataType.INTEGER),
                    new Attribute("Long", Attribute.DataType.LONG),
                    new Attribute("Float", Attribute.DataType.FLOAT),
                    new Attribute("Double", Attribute.DataType.DOUBLE),
                    new Attribute("String", Attribute.DataType.STRING),
                    new Attribute("Geometry", Attribute.DataType.GEOMETRY)
            );


            final EventAggregationOptimizer optimizer = new EventAggregationOptimizer(schema, Set.of(
                    new AttributeCount("Bool"),
                    new AttributeCount("Byte"), new AttributeSum("Byte"), new AttributeMin("Byte"), new AttributeMax("Byte"),
                    new AttributeCount("Short"), new AttributeSum("Short"), new AttributeMin("Short"), new AttributeMax("Short"),
                    new AttributeCount("Int"), new AttributeSum("Int"), new AttributeMin("Int"), new AttributeMax("Int"),
                    new AttributeCount("Long"), new AttributeSum("Long"), new AttributeMin("Long"), new AttributeMax("Long"),
                    new AttributeCount("Float"), new AttributeSum("Float"), new AttributeMin("Float"), new AttributeMax("Float"),
                    new AttributeCount("Double"), new AttributeSum("Double"), new AttributeMin("Double"), new AttributeMax("Double"),
                    new AttributeCount("String"),
                    new AttributeCount("Geometry"), new AttributeBoundingBox("Geometry")
            ));

            final EventAggregateCompiler compiler = new EventAggregateCompiler(schema);

            @Override
            public boolean matchesSource(Stream stream) {
                return stream.getName().equalsIgnoreCase("TEST");
            }

            @Override
            public EventSchema getSchema() {
                return schema;
            }

            @Override
            public AggregatedEventStore getStore() {
                return null;
            }

            @Override
            public AbstractTABPlusTree<SystemTimeKey, SystemTimeEvent> getPrimaryIndex() {
                return null;
            }

            @Override
            public OutOfOrderStore<SystemTimeKey, SystemTimeEvent> getOutOfOrderStore() {
                return null;
            }

            @Override
            public EventAggregateCompiler getAggregateCompiler() {
                return compiler;
            }

            @Override
            public EventAggregationOptimizer getAggregationOptimizer() {
                return optimizer;
            }

            @Override
            public <K extends Comparable<K>> Optional<SecondaryIndex<K>> getSecondaryIndex(String attribtue, Class<K> keyClass) {
                return Optional.empty();
            }

            @Override
            public TABPlusConfig<SystemTimeKey, SystemTimeEvent> getPrimaryIndexConfig() {
                return null;
            }

            @Override
            public ContainerStorageConfig getPrimaryIndexStorageConfig() {
                return null;
            }
        };
    }


    @Test
    public void testSuccess() {
        FilterRegistry r = new FilterRegistry();
        var res = r.translateSMA(store,
            new Less(new Variable("Int"), new IntConstant(10))
        );
        Assert.assertTrue(res.isPresent());
    }

    @Test
    public void testFailure() {
        FilterRegistry r = new FilterRegistry();
        var res = r.translateSMA(store,
                new Not(new Less(new Variable("Int"), new IntConstant(10)))
        );
        Assert.assertFalse(res.isPresent());
    }

}
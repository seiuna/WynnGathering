package wynngathering.config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

public class ValueCycle{
    private transient List<String> values = new ArrayList<>();
    private int index = 0;


    public ValueCycle(int startIndex,String ... values) {
        setValues(List.of(values));
        setIndex(startIndex);
    }

    public synchronized void setValues(List<String> values) {
        this.values = values == null ? new ArrayList<>() : new ArrayList<>(values);
        if (this.values.isEmpty()) {
            this.index = 0;
        } else {
            this.index = Math.floorMod(this.index, this.values.size());
        }
    }

    public synchronized List<String> getValues() {
        return Collections.unmodifiableList(values);
    }

    public synchronized int getIndex() {
        return index;
    }

    public synchronized void setIndex(int index) {
        if (values.isEmpty()) {
            this.index = 0;
        } else {
            this.index = Math.floorMod(index, values.size());
        }
    }

    public synchronized String getCurrent() {
        if (values.isEmpty()) return null;
        return values.get(index);
    }

    public synchronized void next() {
        if (values.isEmpty()) return ;
        index = (index + 1) % values.size();

    }

    public synchronized void previous() {
        if (values.isEmpty()) return ;
        index = (index - 1 + values.size()) % values.size();

    }


}

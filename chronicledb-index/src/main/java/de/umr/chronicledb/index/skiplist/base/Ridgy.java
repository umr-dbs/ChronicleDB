package de.umr.chronicledb.index.skiplist.base;

import de.umr.chronicledb.index.data.TID;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@AllArgsConstructor
public class Ridgy {
    private short level;
    private TID tid;
}

package RoleManagement;

import java.util.*;
import java.util.stream.Collectors;

import PolicyUtils.Policy;

public class Role {

    private final String name;
    Role ascendant;
    private final List<Role> immediateDescendants = new ArrayList<>();

    private final Set<Policy> ownPolicies = new LinkedHashSet<>();

    public Role(String name) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("name must not be blank");
        this.name = name.trim().toLowerCase();
    }


    public String getName() {
        return name;
    }

    public Role getAscendant() {
        return ascendant;
    }

    public List<Role> getImmediateDescendants() {
        return immediateDescendants;
    }

    public Set<Policy> getOwnPolicies() {
        return ownPolicies;
    }

    public boolean addPolicy(Policy p) {
        return p != null && ownPolicies.add(p);
    }

    public boolean removePolicy(Policy p) {
        return p != null && ownPolicies.remove(p);
    }

    public void reparentTo(Role newParent) {
        if (ascendant != null) ascendant.removeDescendant(this);
        newParent.addDescendant(this);
    }

    public void addDescendant(Role child) {
        if (child == null) throw new IllegalArgumentException("child is null");
        if (this.equals(child)) throw new IllegalArgumentException("cannot add a role as its own descendant");


        if (immediateDescendants.contains(child)) {
            throw new IllegalStateException(
                    "descendant '" + child.getName() + "' already defined under '" + this.getName() + "'"
            );
        }


        if (child.ascendant != null) {
            if (this.equals(child.ascendant)) {
                throw new IllegalStateException("role '" + child.getName() + "' is already linked under '" + this.getName() + "'");
            } else {
                throw new IllegalStateException("child '" + child.getName() + "' already has ascendant '" + child.ascendant.getName() + "'");
            }
        }


        if (wouldCreateCycle(child))
            throw new IllegalStateException("link would create a cycle: " + this.getName() + " ↔ " + child.getName());


        child.ascendant = this;
        immediateDescendants.add(child);
    }

    private boolean wouldCreateCycle(Role child) {
        Deque<Role> stack = new ArrayDeque<>();
        stack.push(child);

        while (!stack.isEmpty()) {
            Role cur = stack.pop();
            if (this.equals(cur)) return true;

            List<Role> kids = cur.getImmediateDescendants();
            for (int i = kids.size() - 1; i >= 0; i--) {
                stack.push(kids.get(i));
            }
        }
        return false;
    }


    public void removeDescendant(Role child) {

        if (child == null) return;
        int idx = immediateDescendants.indexOf(child);
        if (idx < 0) {
            throw new IllegalArgumentException(child.getName() + " is not an immediate child of " + this.name);
        }
        Role stored = immediateDescendants.remove(idx);
        stored.ascendant = null;

    }

    public void removeDescendantPromoteSingleChild(Role child) {
        if (child == null) {
            throw new IllegalArgumentException("child is null");
        }

        int idx = immediateDescendants.indexOf(child);
        if (idx < 0) {
            throw new IllegalArgumentException(child.getName() + " is not an immediate child of " + this.name);
        }

        Role storedChild = immediateDescendants.get(idx);
        int k = storedChild.getImmediateDescendants().size();
        if (k != 1) {
            throw new IllegalStateException(
                    "PROMOTE_SINGLE_CHILD requires exactly one immediate descendant; found " + k
            );
        }

        removeDescendantReparentToAscendant(child);
    }


    public void removeDescendantReparentToAscendant(Role child) {
        if (child == null) throw new IllegalArgumentException("child is null");

        int idx = immediateDescendants.indexOf(child);
        if (idx < 0) {
            throw new IllegalArgumentException(child.getName() + " is not an immediate child of " + this.name);
        }

        Role storedChild = immediateDescendants.get(idx);

        List<Role> toMove = new ArrayList<>(storedChild.immediateDescendants);

        for (Role c : toMove) {
            if (immediateDescendants.contains(c)) {
                throw new IllegalStateException(
                        "Cannot reparent: parent '" + this.name + "' already has a child '" + c.getName() + "'"
                );
            }
        }

        immediateDescendants.remove(idx);
        storedChild.ascendant = null;

        for (Role c : toMove) {
            c.ascendant = this;
            immediateDescendants.add(c);
        }

        storedChild.immediateDescendants.clear();
    }


    public Role root() {
        Role r = this;
        while (r.ascendant != null) r = r.ascendant;
        return r;
    }

    public List<Role> pathToRoot() {
        List<Role> path = new ArrayList<>();
        for (Role r = this; r != null; r = r.ascendant) path.add(r);
        return path;
    }


    public Set<Role> descendantsClosure() {
        LinkedHashSet<Role> out = new LinkedHashSet<>();
        Deque<Role> stack = new ArrayDeque<>();
        stack.push(this);

        while (!stack.isEmpty()) {
            Role cur = stack.pop();
            if (out.add(cur)) {
                List<Role> kids = cur.getImmediateDescendants();
                for (int i = kids.size() - 1; i >= 0; i--) {
                    stack.push(kids.get(i));
                }
            }
        }
        return out;
    }


    public boolean isAncestorOf(Role other) {
        if (other == null) return false;
        for (Role r = other.ascendant; r != null; r = r.ascendant) {
            if (this.equals(r)) return true;
        }
        return false;
    }


    public boolean isDescendantOf(Role other) {
        if (other == null) return false;
        return other.isAncestorOf(this);
    }


    public Set<Policy> effectivePolicies() {
        LinkedHashSet<Policy> out = new LinkedHashSet<>();
        for (Role r = this; r != null; r = r.ascendant) {
            out.addAll(r.ownPolicies);
        }
        return out;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Role)) return false;
        Role other = (Role) o;
        return this.name.equals(other.getName());
    }

    @Override
    public int hashCode() {
        return name.hashCode();
    }

    @Override
    public String toString() {
        return "Role{" + name + (ascendant != null ? " ↑ " + ascendant.name : " (root)") + "}";
    }

}

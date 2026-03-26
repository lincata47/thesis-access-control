package RoleManagement;

import java.util.*;
import java.util.stream.Collectors;

import PolicyUtils.Policy;

public class RoleHierarchy {


    private final Map<String, Role> byName = new LinkedHashMap<>();
    private Role root;


    public RoleHierarchy(Role root) {
        this.root = root;
        byName.put(root.getName(), root);
    }

    public void addRole(Role newRole, String parentRole) {

        if (newRole == null) throw new IllegalArgumentException("newRole is null");

        if (parentRole == null || parentRole.trim().isEmpty()) {
            throw new IllegalArgumentException("parentRole is null/blank");
        }

        final String childKey = newRole.getName();
        final String parentKey = parentRole.trim().toLowerCase();

        Role parent = byName.get(parentKey);
        if (parent == null) {
            throw new IllegalArgumentException("Unknown parent role: " + parentRole + " (create/register it before adding children)");
        }


        if (byName.containsKey(childKey)) {
            throw new IllegalStateException("Role '" + childKey + "' already exists in this hierarchy");
        }

        if (newRole.getAscendant() != null) {
            throw new IllegalStateException("New role '" + childKey + "' already has an ascendant: " + newRole.getAscendant().getName());
        }
        if (!newRole.getImmediateDescendants().isEmpty()) {
            throw new IllegalStateException("New role '" + childKey + "' is not a leaf (has descendants already)");
        }
        if (parent.equals(newRole)) {
            throw new IllegalArgumentException("Cannot add a role as a descendant of itself: '" + childKey + "'");
        }

        byName.put(childKey, newRole);
        try {
            parent.addDescendant(newRole);
        } catch (RuntimeException e) {
            byName.remove(childKey);
            throw e;
        }
    }

    public void remove(String roleName) {
        if (roleName == null || roleName.trim().isEmpty()) {
            throw new IllegalArgumentException("roleName is null/blank");
        }
        final String key = roleName.trim().toLowerCase();

        Role node = byName.get(key);
        if (node == null) {
            throw new IllegalArgumentException("Unknown role: " + roleName);
        }
        Set<Role> toRemove = node.descendantsClosure();

        if (node == root) {
            byName.clear();
            root = null;

            for (Role r : toRemove) {
                r.getImmediateDescendants().clear();
            }
            return;
        }


        Role parent = node.getAscendant();
        if (parent != null) {
            parent.removeDescendant(node);
        }

        for (Role r : toRemove) {

            byName.remove(r.getName());

            for (Role c : new ArrayList<>(r.getImmediateDescendants())) {
                c.ascendant = null;
            }
            r.getImmediateDescendants().clear();
            r.ascendant = null;
        }
    }

    public void link(String parentName, String childName) {
        if (parentName == null) throw new IllegalArgumentException("parentName is null");

        if (childName == null) throw new IllegalArgumentException("childName is null");

        String p = parentName.trim().toLowerCase();
        String c = childName.trim().toLowerCase();

        Role parent = byName.get(p);
        Role child = byName.get(c);

        if (parent == null) {
            throw new IllegalArgumentException("Unknown parent role: " + parentName + " (register it in the hierarchy before linking)");
        }
        if (child == null) {
            throw new IllegalArgumentException("Unknown child role: " + childName + " (register it in the hierarchy before linking)");
        }

        parent.addDescendant(child);
    }


    public void removeDescendantReparentToAscendant(String parentName, String childName) {
        if (parentName == null || parentName.trim().isEmpty()) {
            throw new IllegalArgumentException("parentName is null/blank");
        }
        if (childName == null || childName.trim().isEmpty()) {
            throw new IllegalArgumentException("childName is null/blank");
        }

        final String p = parentName.trim().toLowerCase();
        final String c = childName.trim().toLowerCase();

        Role parent = byName.get(p);
        Role child = byName.get(c);

        if (parent == null) {
            throw new IllegalArgumentException("Unknown parent role: " + parentName);
        }
        if (child == null) {
            throw new IllegalArgumentException("Unknown child role: " + childName);
        }
        if (child.getAscendant() == null || !parent.equals(child.getAscendant())) {
            throw new IllegalArgumentException(
                    "Role '" + childName + "' is not an immediate child of '" + parentName + "'"
            );
        }

        parent.removeDescendantReparentToAscendant(child);
    }

    public void removeDescendantPromoteSingleChild(String parentName, String childName) {
        if (parentName == null || parentName.trim().isEmpty()) {
            throw new IllegalArgumentException("parentName is null/blank");
        }
        if (childName == null || childName.trim().isEmpty()) {
            throw new IllegalArgumentException("childName is null/blank");
        }

        final String p = parentName.trim().toLowerCase();
        final String c = childName.trim().toLowerCase();

        Role parent = byName.get(p);
        Role child = byName.get(c);

        if (parent == null) {
            throw new IllegalArgumentException("Unknown parent role: " + parentName);
        }
        if (child == null) {
            throw new IllegalArgumentException("Unknown child role: " + childName);
        }

        if (child.getAscendant() == null || !parent.equals(child.getAscendant())) {
            throw new IllegalArgumentException("Role '" + childName + "' is not an immediate child of '" + parentName + "'");
        }

        parent.removeDescendantPromoteSingleChild(child);
    }


    public List<Role> pathToRoot(String roleName) {
        if (roleName == null || roleName.trim().isEmpty()) {
            throw new IllegalArgumentException("roleName is null/blank");
        }
        Role node = byName.get(roleName.trim().toLowerCase());
        if (node == null) {
            throw new IllegalArgumentException("Unknown role: " + roleName);
        }
        return node.pathToRoot();
    }

    public Role get(String name) {
        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException("name is null/blank");
        }
        return byName.get(name.trim().toLowerCase());
    }

    public boolean attachPolicy(String roleName, Policy p) {
        if (roleName == null || roleName.trim().isEmpty()) {
            throw new IllegalArgumentException("roleName is null/blank");
        }
        if (p == null) {
            throw new IllegalArgumentException("policy is null");
        }
        Role r = byName.get(roleName.trim().toLowerCase());
        if (r == null) {
            throw new IllegalArgumentException("Unknown role: " + roleName);
        }
        return r.addPolicy(p);
    }

    public boolean removePolicy(String roleName, Policy p) {
        if (roleName == null || roleName.trim().isEmpty()) {
            throw new IllegalArgumentException("roleName is null/blank");
        }
        if (p == null) {
            throw new IllegalArgumentException("policy is null");
        }
        Role r = byName.get(roleName.trim().toLowerCase());
        if (r == null) {
            throw new IllegalArgumentException("Unknown role: " + roleName);
        }
        return r.removePolicy(p);
    }


    public Set<Policy> policiesOf(String roleName) {
        if (roleName == null || roleName.trim().isEmpty()) {
            throw new IllegalArgumentException("roleName is null/blank");
        }
        Role r = byName.get(roleName.trim().toLowerCase());
        if (r == null) {
            throw new IllegalArgumentException("Unknown role: " + roleName);
        }

        return new LinkedHashSet<>(r.getOwnPolicies());
    }


    public Set<Policy> effectivePoliciesOf(String roleName) {
        if (roleName == null || roleName.trim().isEmpty()) {
            throw new IllegalArgumentException("roleName is null/blank");
        }
        Role r = byName.get(roleName.trim().toLowerCase());
        if (r == null) {
            throw new IllegalArgumentException("Unknown role: " + roleName);
        }

        return r.effectivePolicies();
    }

    public Role getRoot() {
        return root;
    }


    public Set<Role> descendantsClosure(String roleName) {
        if (roleName == null || roleName.trim().isEmpty()) {
            throw new IllegalArgumentException("roleName is null/blank");
        }
        Role node = byName.get(roleName.trim().toLowerCase());
        if (node == null) {
            throw new IllegalArgumentException("Unknown role: " + roleName);
        }
        return node.descendantsClosure();
    }

    public List<String> descendantNames(String roleName) {
        return descendantsClosure(roleName).stream()
                .map(Role::getName)
                .collect(Collectors.toList());
    }


    public Role renameRole(String oldName, String newName) {
        if (oldName == null || oldName.trim().isEmpty())
            throw new IllegalArgumentException("oldName is null/blank");
        if (newName == null || newName.trim().isEmpty())
            throw new IllegalArgumentException("newName is null/blank");

        final String oldKey = oldName.trim().toLowerCase();
        final String newKey = newName.trim().toLowerCase();

        if (oldKey.equals(newKey)) {
            Role same = byName.get(oldKey);
            if (same == null) throw new IllegalArgumentException("Unknown role: " + oldName);
            return same;
        }

        Role node = byName.get(oldKey);
        if (node == null)
            throw new IllegalArgumentException("Unknown role: " + oldName);

        if (byName.containsKey(newKey))
            throw new IllegalStateException("Role with new name already exists: " + newName);

        Role replacement = new Role(newName);

        for (Policy p : node.getOwnPolicies()) {
            replacement.addPolicy(p);
        }

        Role parent = node.getAscendant();
        if (parent != null) {
            parent.addDescendant(replacement);
        } else {
            this.root = replacement;
        }

        List<Role> kids = new ArrayList<>(node.getImmediateDescendants());
        for (Role child : kids) {
            node.removeDescendant(child);
            replacement.addDescendant(child);
        }

        if (parent != null) {
            parent.removeDescendant(node);
        }

        byName.remove(oldKey);
        byName.put(newKey, replacement);

        return replacement;
    }

}



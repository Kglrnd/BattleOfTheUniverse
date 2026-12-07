# Battle of the Universe – Closed-Beta-VM (Oracle Cloud Always Free)
# Für OCI Resource Manager, Anleitung: deploy/ORACLE.md, Schritt 3.

terraform {
  required_providers {
    oci = { source = "oracle/oci" }
  }
}

provider "oci" {}

# Füllt der Resource Manager automatisch mit dem gewählten Compartment.
variable "compartment_ocid" {
  description = "Compartment für alle Ressourcen (Standard: das beim Stack gewählte)"
}

# Bei "Out of capacity" hier 1 / 2 / 3 durchprobieren.
variable "availability_domain_number" {
  description = "Availability Domain (1-3); bei \"Out of capacity\" eine andere probieren"
  default     = 1
}

variable "ssh_public_key" {
  description = "Inhalt von ~/.ssh/oracle_botu.pub"
}

# Always Free erlaubt insgesamt 4 OCPUs / 24 GB auf A1.Flex.
variable "ocpus" {
  default = 2
}

variable "memory_in_gbs" {
  default = 12
}

data "oci_identity_availability_domains" "ads" {
  compartment_id = var.compartment_ocid
}

# Neuestes Canonical Ubuntu 24.04 (nicht Minimal) für ARM/A1.Flex
data "oci_core_images" "ubuntu" {
  compartment_id           = var.compartment_ocid
  operating_system         = "Canonical Ubuntu"
  operating_system_version = "24.04"
  shape                    = "VM.Standard.A1.Flex"
  sort_by                  = "TIMECREATED"
  sort_order               = "DESC"
}

resource "oci_core_vcn" "botu" {
  cidr_block     = "10.0.0.0/16"
  compartment_id = var.compartment_ocid
  display_name   = "botu-vcn"
  dns_label      = "botuvcn"
}

resource "oci_core_internet_gateway" "botu" {
  compartment_id = var.compartment_ocid
  display_name   = "botu-igw"
  enabled        = true
  vcn_id         = oci_core_vcn.botu.id
}

resource "oci_core_default_route_table" "botu" {
  manage_default_resource_id = oci_core_vcn.botu.default_route_table_id
  route_rules {
    destination       = "0.0.0.0/0"
    destination_type  = "CIDR_BLOCK"
    network_entity_id = oci_core_internet_gateway.botu.id
  }
}

# Oracle-Firewall (Security List): SSH, HTTP, HTTPS rein, alles raus
resource "oci_core_default_security_list" "botu" {
  manage_default_resource_id = oci_core_vcn.botu.default_security_list_id

  egress_security_rules {
    protocol    = "all"
    destination = "0.0.0.0/0"
  }

  ingress_security_rules {
    protocol = "6"
    source   = "0.0.0.0/0"
    tcp_options {
      min = 22
      max = 22
    }
  }
  ingress_security_rules {
    protocol = "6"
    source   = "0.0.0.0/0"
    tcp_options {
      min = 80
      max = 80
    }
  }
  ingress_security_rules {
    protocol = "6"
    source   = "0.0.0.0/0"
    tcp_options {
      min = 443
      max = 443
    }
  }
  # ICMP wie in Oracles Standardregeln (Path-MTU-Discovery)
  ingress_security_rules {
    protocol = "1"
    source   = "0.0.0.0/0"
    icmp_options {
      type = 3
      code = 4
    }
  }
  ingress_security_rules {
    protocol = "1"
    source   = "10.0.0.0/16"
    icmp_options {
      type = 3
    }
  }
}

resource "oci_core_subnet" "botu" {
  cidr_block        = "10.0.0.0/24"
  compartment_id    = var.compartment_ocid
  display_name      = "botu-subnet"
  dns_label         = "botusubnet"
  vcn_id            = oci_core_vcn.botu.id
  route_table_id    = oci_core_vcn.botu.default_route_table_id
  security_list_ids = [oci_core_vcn.botu.default_security_list_id]
}

resource "oci_core_instance" "botu" {
  availability_domain = data.oci_identity_availability_domains.ads.availability_domains[var.availability_domain_number - 1].name
  compartment_id      = var.compartment_ocid
  display_name        = "botu-beta"
  shape               = "VM.Standard.A1.Flex"

  shape_config {
    ocpus         = var.ocpus
    memory_in_gbs = var.memory_in_gbs
  }

  source_details {
    source_type = "image"
    source_id   = data.oci_core_images.ubuntu.images[0].id
  }

  create_vnic_details {
    subnet_id                 = oci_core_subnet.botu.id
    display_name              = "botu"
    assign_public_ip          = true
    assign_private_dns_record = true
  }

  metadata = {
    ssh_authorized_keys = var.ssh_public_key
    # Erledigt beim ersten Boot ORACLE.md Schritt 4b (iptables) und 5 (Updates, Docker)
    user_data = base64encode(<<-CLOUDINIT
      #cloud-config
      package_update: true
      package_upgrade: true
      runcmd:
        - iptables -I INPUT 6 -m state --state NEW -p tcp --dport 80 -j ACCEPT
        - iptables -I INPUT 6 -m state --state NEW -p tcp --dport 443 -j ACCEPT
        - netfilter-persistent save
        - curl -fsSL https://get.docker.com | sh
        - usermod -aG docker ubuntu
    CLOUDINIT
    )
  }

  instance_options {
    are_legacy_imds_endpoints_disabled = true
  }
  is_pv_encryption_in_transit_enabled = true

  availability_config {
    recovery_action = "RESTORE_INSTANCE"
  }

  agent_config {
    is_management_disabled = false
    is_monitoring_disabled = false
  }

  # Ein späteres neueres Ubuntu-Image oder geänderte cloud-init sollen die VM nicht neu bauen
  lifecycle {
    ignore_changes = [source_details[0].source_id, metadata]
  }
}

output "public_ip" {
  value = oci_core_instance.botu.public_ip
}

output "ssh" {
  value = "ssh -i ~/.ssh/oracle_botu ubuntu@${oci_core_instance.botu.public_ip}"
}

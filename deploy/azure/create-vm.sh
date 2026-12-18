#!/usr/bin/env bash
# Creates the Azure resources: one resource group, one Linux VM (8 GB), a public address with a free DNS name,
# and a firewall that opens only SSH (from your address only), HTTP and HTTPS.
# Run it in Azure Cloud Shell (Bash) or any shell where "az login" has been done.
#
#   export DNS_LABEL=refill-chirag-demo        # your own unique name: lowercase letters, digits, dashes
#   export MY_IP=203.0.113.7                   # your public address (search "what is my ip")
#   export SSH_PUBLIC_KEY="$(cat id_ed25519.pub)"   # the PUBLIC key text (never the private one)
#   bash create-vm.sh
set -euo pipefail

: "${DNS_LABEL:?Set DNS_LABEL (a unique lowercase name)}"
: "${MY_IP:?Set MY_IP (your public address)}"
: "${SSH_PUBLIC_KEY:?Set SSH_PUBLIC_KEY (the text of your .pub file)}"

LOCATION="${LOCATION:-centralindia}"
SIZE="${SIZE:-Standard_B2ps_v2}"      # 2 vCPU, 8 GB, Arm. If Azure says the size is not available: SIZE=Standard_B2as_v2 (AMD, same memory)
RG="${RG:-rg-refill}"
VM="${VM:-refill-vm}"
NSG="$VM-nsg"
SHUTDOWN_UTC="${SHUTDOWN_UTC:-1730}"  # 17:30 UTC = 23:00 India time. The VM stops by itself every night (saves credit).

# Arm sizes (B2ps_v2, B2pls_v2, ...) need the Arm build of Ubuntu.
if [[ "$SIZE" =~ ^Standard_[A-Za-z]+[0-9]+p ]]; then
  IMAGE="Canonical:ubuntu-24_04-lts:server-arm64:latest"
else
  IMAGE="Canonical:ubuntu-24_04-lts:server:latest"
fi

echo "Creating $VM ($SIZE, $IMAGE) in $LOCATION ..."
az group create --name "$RG" --location "$LOCATION" --output none

az network nsg create --resource-group "$RG" --name "$NSG" --output none
az network nsg rule create --resource-group "$RG" --nsg-name "$NSG" --name ssh-from-me --priority 100 \
  --access Allow --protocol Tcp --destination-port-ranges 22 --source-address-prefixes "$MY_IP/32" --output none
az network nsg rule create --resource-group "$RG" --nsg-name "$NSG" --name http --priority 110 \
  --access Allow --protocol Tcp --destination-port-ranges 80 --output none
az network nsg rule create --resource-group "$RG" --nsg-name "$NSG" --name https --priority 120 \
  --access Allow --protocol '*' --destination-port-ranges 443 --output none

az vm create \
  --resource-group "$RG" --name "$VM" --location "$LOCATION" \
  --size "$SIZE" --image "$IMAGE" \
  --admin-username azureuser --ssh-key-values "$SSH_PUBLIC_KEY" --authentication-type ssh \
  --os-disk-size-gb 64 --storage-sku StandardSSD_LRS \
  --nsg "$NSG" --nsg-rule NONE \
  --public-ip-address "$VM-ip" --public-ip-sku Standard --public-ip-address-dns-name "$DNS_LABEL" \
  --output none

# Best effort: the nightly stop. If it fails, stop the VM yourself (see STEP-8B.md).
az vm auto-shutdown --resource-group "$RG" --name "$VM" --time "$SHUTDOWN_UTC" --output none \
  || echo "Could not set the nightly shutdown. Remember to deallocate the VM when you are not using it."

FQDN="$(az network public-ip show --resource-group "$RG" --name "$VM-ip" --query dnsSettings.fqdn --output tsv)"
echo
echo "Done. Your address: $FQDN"
echo "Next:  ssh azureuser@$FQDN"
